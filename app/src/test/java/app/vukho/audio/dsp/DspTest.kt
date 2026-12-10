package app.vukho.audio.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DspTest {
    private fun tone(hz: Double, rate: Int, count: Int, amp: Double = 0.5, phase: Double = 0.0) =
        FloatArray(count) { (amp * sin(2 * PI * hz * it / rate + phase)).toFloat() }

    /** Amplitude of [hz] in [x] (Goertzel), over the given range. */
    private fun amplitude(x: FloatArray, hz: Double, rate: Int, from: Int, to: Int): Double {
        var re = 0.0
        var im = 0.0
        for (i in from until to) {
            val a = 2 * PI * hz * i / rate
            re += x[i] * cos(a)
            im += x[i] * sin(a)
        }
        return 2 * sqrt(re * re + im * im) / (to - from)
    }

    private fun rms(x: FloatArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += x[i].toDouble() * x[i]
        return sqrt(s / (to - from))
    }

    @Test
    fun fftRoundTrips() {
        val fft = Fft(64)
        val rnd = Random(1)
        val re = DoubleArray(64) { rnd.nextDouble() - 0.5 }
        val im = DoubleArray(64)
        val original = re.copyOf()
        fft.forward(re, im)
        fft.inverse(re, im)
        for (i in 0 until 64) {
            assertEquals(original[i], re[i], 1e-9)
            assertEquals(0.0, im[i], 1e-9)
        }
    }

    @Test
    fun resamplerKeepsSpeechAndBlocksAliases() {
        val rate = 48_000
        val count = rate
        val speech = ToSpeechRate(rate).process(tone(1_000.0, rate, count))
        assertEquals(16_000.0, speech.size.toDouble(), 3.0)
        assertEquals(0.5, amplitude(speech, 1_000.0, 16_000, 2_000, 14_000), 0.02)
        // 12 kHz would fold down to 4 kHz without the anti-alias filter.
        val cymbal = ToSpeechRate(rate).process(tone(12_000.0, rate, count))
        assertTrue(amplitude(cymbal, 4_000.0, 16_000, 2_000, 14_000) < 0.005)
    }

    @Test
    fun resamplerIsSeamlessAcrossChunks() {
        val input = FloatArray(30_000) { (Random(it).nextDouble() - 0.5).toFloat() }
        val whole = ToSpeechRate(48_000).process(input)
        val chunked = ToSpeechRate(48_000)
        val pieces = ArrayList<Float>()
        var offset = 0
        val rnd = Random(7)
        while (offset < input.size) {
            val n = minOf(rnd.nextInt(1, 2_000), input.size - offset)
            pieces.addAll(chunked.process(input.copyOfRange(offset, offset + n)).toList())
            offset += n
        }
        assertArrayEquals(whole, pieces.toFloatArray(), 1e-6f)
    }

    @Test
    fun focusOffIsTransparent() {
        val focus = SpeechFocus().apply { musicSuppression = false }
        val rnd = Random(3)
        val l = FloatArray(8_192) { (rnd.nextDouble() - 0.5).toFloat() }
        val r = FloatArray(8_192) { (rnd.nextDouble() - 0.5).toFloat() }
        val out = focus.process(l, r, l.size)
        for (j in SpeechFocus.N until out.size) {
            val mid = 0.5f * (l[j - SpeechFocus.LATENCY] + r[j - SpeechFocus.LATENCY])
            assertEquals(mid, out[j], 1e-5f)
        }
    }

    @Test
    fun focusKeepsCentredVoiceAndLowersWideMusic() {
        val rate = 16_000
        val n = rate * 3
        val voice = tone(1_000.0, rate, n, amp = 0.3)
        // Wide music: a 2.5 kHz line hard left and decorrelated noise in both channels.
        val rnd = Random(11)
        val music = tone(2_500.0, rate, n, amp = 0.3)
        val l = FloatArray(n) { voice[it] + music[it] + 0.05f * (rnd.nextFloat() - 0.5f) }
        val r = FloatArray(n) { voice[it] + 0.05f * (rnd.nextFloat() - 0.5f) }

        val on = SpeechFocus().process(l, r, n)
        val off = SpeechFocus().apply { musicSuppression = false }.process(l, r, n)
        val from = rate
        val to = on.size

        val voiceKept = amplitude(on, 1_000.0, rate, from, to) / amplitude(off, 1_000.0, rate, from, to)
        val musicKept = amplitude(on, 2_500.0, rate, from, to) / amplitude(off, 2_500.0, rate, from, to)
        assertTrue("voice kept $voiceKept", voiceKept > 0.85)
        assertTrue("music kept $musicKept", musicKept < 0.25)
    }

    @Test
    fun focusCutsRumbleEvenInMono() {
        val rate = 16_000
        val n = rate * 2
        val hum = tone(50.0, rate, n)
        val out = SpeechFocus().process(hum, null, n)
        assertTrue(amplitude(out, 50.0, rate, rate / 2, out.size) < 0.05)
    }

    @Test
    fun levelerLiftsQuietSpeechAndNeverClips() {
        val rate = 16_000
        val quiet = tone(440.0, rate, rate * 4, amp = 0.02)
        val leveler = Leveler()
        leveler.process(quiet)
        val level = rms(quiet, rate * 3, rate * 4)
        assertEquals(Leveler.TARGET, level, Leveler.TARGET * 0.3)

        val loud = tone(440.0, rate, rate * 2, amp = 1.0)
        Leveler().process(loud)
        assertTrue(loud.all { abs(it) <= 1f })
    }

    @Test
    fun levelerDoesNotPumpSilence() {
        val rate = 16_000
        val hiss = FloatArray(rate * 3) { ((Random(it).nextDouble() - 0.5) * 0.002).toFloat() }
        val leveler = Leveler()
        leveler.process(hiss)
        assertEquals(1.0, leveler.currentGain, 1e-9)
    }

    @Test
    fun pipelineTurnsStereo48kIntoSpeechRateMono() {
        val frames = 48_000
        val pcm = ByteArray(frames * 4)
        for (i in 0 until frames) {
            val v = (8_000 * sin(2 * PI * 700 * i / 48_000.0)).toInt()
            pcm[i * 4] = v.toByte(); pcm[i * 4 + 1] = (v shr 8).toByte()
            pcm[i * 4 + 2] = v.toByte(); pcm[i * 4 + 3] = (v shr 8).toByte()
        }
        val out = SpeechPipeline(48_000, 2) { true }.process(pcm, pcm.size)
        // ~1 s at 16 kHz, minus the STFT warm-up that is still in flight.
        assertTrue(out.size in 30_000..32_000)
        assertEquals(0, out.size % 2)
    }
}
