package app.vukho.audio.dsp

/**
 * Everything between AudioRecord and the Live API, for one capture session:
 * interleaved PCM16 at the capture rate → 16 kHz → dialogue focus → leveller
 * → 16 kHz mono PCM16. [musicSuppression] is polled per buffer, so the setting
 * applies live.
 */
class SpeechPipeline(
    sampleRate: Int,
    private val channels: Int,
    private val musicSuppression: () -> Boolean,
) {
    private val left = ToSpeechRate(sampleRate)
    private val right = if (channels == 2) ToSpeechRate(sampleRate) else null
    private val focus = SpeechFocus()
    private val leveler = Leveler()

    init {
        require(channels == 1 || channels == 2)
    }

    fun process(pcm: ByteArray, size: Int): ByteArray {
        val frameBytes = channels * 2
        val frames = size / frameBytes
        if (frames <= 0) return ByteArray(0)
        val l = FloatArray(frames)
        val r = if (channels == 2) FloatArray(frames) else null
        var offset = 0
        for (i in 0 until frames) {
            l[i] = read(pcm, offset) / 32768f
            if (r != null) r[i] = read(pcm, offset + 2) / 32768f
            offset += frameBytes
        }
        val l16 = left.process(l, frames)
        val r16 = r?.let { right!!.process(it, frames) }
        val count = if (r16 != null) minOf(l16.size, r16.size) else l16.size
        focus.musicSuppression = musicSuppression()
        val mono = focus.process(l16, r16, count)
        leveler.process(mono)
        val out = ByteArray(mono.size * 2)
        for (i in mono.indices) {
            val v = (mono[i] * 32767f).toInt().coerceIn(-32768, 32767)
            out[i * 2] = (v and 0xFF).toByte()
            out[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun read(bytes: ByteArray, index: Int): Int =
        ((bytes[index + 1].toInt()) shl 8) or (bytes[index].toInt() and 0xFF)
}
