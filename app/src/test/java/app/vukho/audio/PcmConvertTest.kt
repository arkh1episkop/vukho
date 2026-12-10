package app.vukho.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class PcmConvertTest {
    @Test
    fun chunkBytesMatchGeminiFrame() {
        assertEquals(3200, PcmConvert.chunkBytes(16_000, 1, 100))
        assertEquals(9600, PcmConvert.chunkBytes(48_000, 1, 100))
        assertEquals(19_200, PcmConvert.chunkBytes(48_000, 2, 100))
    }

    @Test
    fun decimates48kSilenceTo16k() {
        val input = ByteArray(PcmConvert.chunkBytes(48_000, 1, 100))
        val out = PcmConvert.resampleMonoPcm16Le(input, 48_000, 16_000)
        assertEquals(3200, out.size)
        assertEquals(0, out.sumOf { it.toInt() })
    }

    @Test
    fun resamples44100ChunkTo16k() {
        val input = ByteArray(PcmConvert.chunkBytes(44_100, 1, 100))
        assertEquals(8820, input.size)
        val out = PcmConvert.resampleMonoPcm16Le(input, 44_100, 16_000)
        assertEquals(3200, out.size)
    }

    @Test
    fun keepsConstantSignalThroughDecimation() {
        val samples = IntArray(6) { 3000 }
        val bytes = write(samples)
        val out = read(PcmConvert.resampleMonoPcm16Le(bytes, 48_000, 16_000))
        assertEquals(2, out.size)
        assertEquals(3000, out[0])
        assertEquals(3000, out[1])
    }

    @Test
    fun averagesStereoToMono() {
        val stereo = write(intArrayOf(1000, 3000, -1000, -3000))
        val mono = read(PcmConvert.downmixStereoToMono(stereo))
        assertEquals(2, mono.size)
        assertEquals(2000, mono[0])
        assertEquals(-2000, mono[1])
    }

    @Test
    fun identityAndOddByte() {
        val even = byteArrayOf(1, 2, 3, 4)
        val same = PcmConvert.resampleMonoPcm16Le(even, 16_000, 16_000)
        assertEquals(even.toList(), same.toList())
        val odd = PcmConvert.resampleMonoPcm16Le(byteArrayOf(1, 2, 3), 16_000, 16_000)
        assertEquals(2, odd.size)
        assertEquals(0, PcmConvert.resampleMonoPcm16Le(ByteArray(0), 16_000, 16_000).size)
    }

    @Test
    fun upsamplesDc() {
        val input = write(IntArray(10) { -500 })
        val out = read(PcmConvert.resampleMonoPcm16Le(input, 24_000, 48_000))
        assertEquals(20, out.size)
        out.forEach { assertEquals(-500, it) }
    }

    private fun write(samples: IntArray): ByteArray {
        val out = ByteArray(samples.size * 2)
        samples.forEachIndexed { index, value ->
            val sample = value.coerceIn(-32768, 32767)
            out[index * 2] = (sample and 0xFF).toByte()
            out[index * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun read(bytes: ByteArray): IntArray {
        val out = IntArray(bytes.size / 2)
        for (index in out.indices) {
            val low = bytes[index * 2].toInt() and 0xFF
            val high = bytes[index * 2 + 1].toInt()
            out[index] = (high shl 8) or low
        }
        return out
    }
}
