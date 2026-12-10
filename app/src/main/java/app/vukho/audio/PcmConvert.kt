package app.vukho.audio

/**
 * PCM16 little-endian helpers used between AudioRecord and Gemini.
 * Input to the Live API is 16 kHz mono. Playback capture is often 44.1 or 48 kHz.
 */
object PcmConvert {
    fun chunkBytes(sampleRate: Int, channels: Int, durationMs: Int): Int {
        require(sampleRate > 0 && channels > 0 && durationMs > 0)
        val bytes = sampleRate.toLong() * channels.toLong() * 2L * durationMs / 1000L
        return ((bytes / 2L) * 2L).toInt()
    }

    fun resampleMonoPcm16Le(input: ByteArray, fromRate: Int, toRate: Int): ByteArray {
        require(fromRate > 0 && toRate > 0)
        val even = input.size - (input.size % 2)
        if (even <= 0) return ByteArray(0)
        val samples = readShorts(input, even)
        if (fromRate == toRate) return writeShorts(samples)
        val out = if (fromRate % toRate == 0) {
            decimate(samples, fromRate / toRate)
        } else {
            interpolate(samples, fromRate, toRate)
        }
        return writeShorts(out)
    }

    fun downmixStereoToMono(interleavedLe: ByteArray): ByteArray {
        val frames = interleavedLe.size / 4
        if (frames <= 0) return ByteArray(0)
        val out = ByteArray(frames * 2)
        var input = 0
        var output = 0
        repeat(frames) {
            val left = readShort(interleavedLe, input)
            val right = readShort(interleavedLe, input + 2)
            writeShort(out, output, (left + right) / 2)
            input += 4
            output += 2
        }
        return out
    }

    private fun decimate(samples: IntArray, factor: Int): IntArray {
        if (factor <= 1) return samples
        val count = samples.size / factor
        if (count <= 0) return IntArray(0)
        val out = IntArray(count)
        var index = 0
        while (index < count) {
            var sum = 0
            val base = index * factor
            var k = 0
            while (k < factor) {
                sum += samples[base + k]
                k++
            }
            out[index] = sum / factor
            index++
        }
        return out
    }

    private fun interpolate(samples: IntArray, fromRate: Int, toRate: Int): IntArray {
        if (samples.isEmpty()) return IntArray(0)
        val outCount = ((samples.size.toLong() * toRate) / fromRate).toInt()
        if (outCount <= 0) return IntArray(0)
        val out = IntArray(outCount)
        val last = samples.lastIndex
        val step = fromRate.toDouble() / toRate.toDouble()
        var i = 0
        while (i < outCount) {
            val position = i * step
            val i0 = position.toInt().coerceIn(0, last)
            val i1 = (i0 + 1).coerceAtMost(last)
            val fraction = (position - i0).coerceIn(0.0, 1.0)
            val mixed = samples[i0] * (1.0 - fraction) + samples[i1] * fraction
            out[i] = mixed.toInt().coerceIn(-32768, 32767)
            i++
        }
        return out
    }

    private fun readShorts(bytes: ByteArray, evenSize: Int): IntArray {
        val samples = IntArray(evenSize / 2)
        var i = 0
        var s = 0
        while (i < evenSize) {
            samples[s] = readShort(bytes, i)
            i += 2
            s++
        }
        return samples
    }

    private fun writeShorts(samples: IntArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        var i = 0
        while (i < samples.size) {
            writeShort(out, i * 2, samples[i])
            i++
        }
        return out
    }

    private fun readShort(bytes: ByteArray, index: Int): Int {
        val low = bytes[index].toInt() and 0xFF
        val high = bytes[index + 1].toInt()
        return (high shl 8) or low
    }

    private fun writeShort(bytes: ByteArray, index: Int, value: Int) {
        val sample = value.coerceIn(-32768, 32767)
        bytes[index] = (sample and 0xFF).toByte()
        bytes[index + 1] = ((sample shr 8) and 0xFF).toByte()
    }
}
