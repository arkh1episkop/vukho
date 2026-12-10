package app.vukho.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Process
import app.vukho.audio.dsp.SpeechPipeline
import app.vukho.audio.dsp.ToSpeechRate

interface AudioPump {
    fun start()
    fun stop()
}

/**
 * Captures other apps' playback and never our own: the match list omits
 * USAGE_ASSISTANCE_ACCESSIBILITY (the stream we play on), and our UID is excluded.
 */
class PlaybackCapturer(
    private val projection: MediaProjection,
    private val onPcm: (ByteArray) -> Unit,
    private val onError: (String) -> Unit,
    private val musicSuppression: () -> Boolean,
) : AudioPump {
    private var record: AudioRecord? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    override fun start() {
        val opened = try {
            open()
        } catch (error: Throwable) {
            onError(error.message ?: "Не удалось открыть захват звука")
            return
        }
        if (opened == null) {
            onError("Не удалось открыть захват звука")
            return
        }
        record = opened.record
        running = true
        thread = pump(opened, musicSuppression, { running }, onPcm, onError)
    }

    override fun stop() {
        running = false
        try {
            record?.stop()
        } catch (_: IllegalStateException) {
        }
        thread?.join(700)
        try {
            record?.release()
        } catch (_: Exception) {
        }
        record = null
        thread = null
    }

    private fun open(): Opened? {
        val config = AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .excludeUid(Process.myUid())
            .build()
        for (candidate in CapturePlan.playback) {
            val opened = openRecord(candidate.sampleRate, candidate.channels) { format, min ->
                AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(config)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(min * 2)
                    .build()
            }
            if (opened != null) return opened
        }
        return null
    }
}

class MicCapturer(
    private val onPcm: (ByteArray) -> Unit,
    private val onError: (String) -> Unit,
    private val musicSuppression: () -> Boolean,
) : AudioPump {
    private var record: AudioRecord? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    override fun start() {
        val opened = try {
            open(MediaRecorder.AudioSource.VOICE_RECOGNITION) ?: open(MediaRecorder.AudioSource.MIC)
        } catch (error: Throwable) {
            onError(error.message ?: "Не удалось открыть микрофон")
            return
        }
        if (opened == null) {
            onError("Не удалось открыть микрофон")
            return
        }
        record = opened.record
        running = true
        thread = pump(opened, musicSuppression, { running }, onPcm, onError)
    }

    override fun stop() {
        running = false
        try {
            record?.stop()
        } catch (_: IllegalStateException) {
        }
        thread?.join(700)
        try {
            record?.release()
        } catch (_: Exception) {
        }
        record = null
        thread = null
    }

    private fun open(source: Int): Opened? {
        for (candidate in CapturePlan.microphone) {
            val opened = openRecord(candidate.sampleRate, candidate.channels) { format, min ->
                AudioRecord.Builder()
                    .setAudioSource(source)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(min * 2)
                    .build()
            }
            if (opened != null) return opened
        }
        return null
    }
}

private data class Opened(val record: AudioRecord, val sampleRate: Int, val channels: Int)

private fun openRecord(
    sampleRate: Int,
    channels: Int,
    build: (AudioFormat, Int) -> AudioRecord,
): Opened? {
    val mask = channelMask(channels)
    val min = AudioRecord.getMinBufferSize(sampleRate, mask, AudioFormat.ENCODING_PCM_16BIT)
    if (min <= 0) return null
    val format = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(sampleRate)
        .setChannelMask(mask)
        .build()
    val audio = try {
        build(format, min)
    } catch (_: SecurityException) {
        return null
    } catch (_: IllegalArgumentException) {
        return null
    } catch (_: UnsupportedOperationException) {
        return null
    }
    if (audio.state != AudioRecord.STATE_INITIALIZED) {
        audio.release()
        return null
    }
    return Opened(audio, sampleRate, channels)
}

private fun channelMask(channels: Int): Int =
    if (channels == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO

private fun pump(
    opened: Opened,
    musicSuppression: () -> Boolean,
    running: () -> Boolean,
    onPcm: (ByteArray) -> Unit,
    onError: (String) -> Unit,
): Thread {
    val record = opened.record
    val thread = Thread {
        val frame = opened.channels * 2
        val pipeline = SpeechPipeline(opened.sampleRate, opened.channels, musicSuppression)
        val chunker = PcmChunker(PcmConvert.chunkBytes(ToSpeechRate.SPEECH_RATE, 1, 100))
        val readBytes = PcmConvert.chunkBytes(opened.sampleRate, opened.channels, 20)
        val buffer = ByteArray(maxOf(record.bufferSizeInFrames * frame, readBytes))
        try {
            record.startRecording()
            while (running()) {
                val read = record.read(buffer, 0, buffer.size)
                if (read < frame) continue
                val ready = pipeline.process(buffer, read - (read % frame))
                for (piece in chunker.push(ready)) onPcm(piece)
            }
        } catch (error: Throwable) {
            if (running()) onError(error.message ?: "Ошибка захвата звука")
        }
    }
    thread.name = "vukho-capture"
    thread.isDaemon = true
    thread.start()
    return thread
}
