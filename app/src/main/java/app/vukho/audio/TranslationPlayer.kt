package app.vukho.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import app.vukho.gemini.GeminiModels
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Plays translated speech on the accessibility stream so it is not part of the
 * media usages we capture, and so lowering STREAM_MUSIC does not silence us.
 */
class TranslationPlayer {
    private val queue = ArrayBlockingQueue<ByteArray>(32)
    private var track: AudioTrack? = null
    private var outputRate = GeminiModels.OUTPUT_RATE
    private var thread: Thread? = null

    @Volatile
    private var running = false

    @Volatile
    private var epoch = 0

    @Volatile
    private var userVolume = 1f

    @Volatile
    private var paused = false

    fun start() {
        val opened = build(GeminiModels.OUTPUT_RATE) ?: build(48_000)?.also { outputRate = 48_000 }
        checkNotNull(opened) { "AudioTrack" }
        track = opened
        opened.play()
        running = true
        thread = Thread {
            try {
                val current = opened
                while (running) {
                    val pcm = queue.poll(200, TimeUnit.MILLISECONDS) ?: continue
                    if (!running) break
                    val token = epoch
                    val wrote = try {
                        current.write(pcm, 0, pcm.size)
                    } catch (_: Throwable) {
                        -1
                    }
                    if (token != epoch) {
                        quietFlush(current)
                    }
                    if (wrote < 0 && running) break
                }
            } catch (_: Throwable) {
                running = false
            }
        }.also {
            it.name = "vukho-play"
            it.isDaemon = true
            it.start()
        }
        applyGain()
    }

    fun enqueue(pcm24: ByteArray) {
        if (!running || pcm24.isEmpty()) return
        val data = if (outputRate == GeminiModels.OUTPUT_RATE) {
            pcm24
        } else {
            PcmConvert.resampleMonoPcm16Le(pcm24, GeminiModels.OUTPUT_RATE, outputRate)
        }
        if (data.isEmpty()) return
        if (!queue.offer(data)) {
            queue.poll()
            queue.offer(data)
        }
    }

    fun flush() {
        epoch++
        queue.clear()
        track?.let { quietFlush(it) }
    }

    fun setUserVolume(volume: Float) {
        userVolume = volume.coerceIn(0f, 1f)
        applyGain()
    }

    fun setPaused(value: Boolean) {
        paused = value
        applyGain()
        if (value) flush()
    }

    fun stop() {
        running = false
        epoch++
        queue.clear()
        thread?.join(700)
        thread = null
        track?.let {
            try {
                it.pause()
                it.flush()
                it.stop()
            } catch (_: IllegalStateException) {
            }
            it.release()
        }
        track = null
    }

    private fun applyGain() {
        val gain = if (paused) 0f else userVolume
        try {
            track?.setVolume(gain)
        } catch (_: IllegalStateException) {
        }
    }

    private fun quietFlush(current: AudioTrack) {
        try {
            current.pause()
            current.flush()
            if (running) current.play()
        } catch (_: IllegalStateException) {
        }
    }

    private fun build(sampleRate: Int): AudioTrack? {
        val min = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (min <= 0) return null
        val buffer = maxOf(min, sampleRate * 2 * 120 / 1000)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val audio = try {
            AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(buffer)
                .build()
        } catch (_: Throwable) {
            return null
        }
        if (audio.state != AudioTrack.STATE_INITIALIZED) {
            audio.release()
            return null
        }
        return audio
    }
}
