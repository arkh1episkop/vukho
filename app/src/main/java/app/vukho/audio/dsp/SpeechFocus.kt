package app.vukho.audio.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pulls dialogue forward from a stereo mix at 16 kHz.
 *
 * Voices in videos are almost always mixed to the centre: the same signal in
 * both channels. Music, ambience and effects are usually spread wide. For every
 * frequency bin we measure how centred the sound is (2·Re(L·R̄)/(|L|²+|R|²),
 * smoothed over ~50 ms) and keep centred energy while turning wide energy down
 * by up to [FLOOR_DB]. Rumble under ~120 Hz carries no speech and is cut too.
 *
 * With [musicSuppression] off, or with mono input, the centre test is skipped;
 * off means a clean pass-through (just the STFT delay of [LATENCY] samples).
 * STFT: 512-point sqrt-Hann, 50% overlap, which reconstructs exactly.
 */
class SpeechFocus(private val sampleRate: Int = ToSpeechRate.SPEECH_RATE) {
    @Volatile
    var musicSuppression: Boolean = true

    private val window = DoubleArray(N) { sqrt(0.5 - 0.5 * cos(2.0 * PI * it / N)) }
    private val fft = Fft(N)
    private val histL = DoubleArray(N)
    private val histR = DoubleArray(N)
    private val stageL = DoubleArray(HOP)
    private val stageR = DoubleArray(HOP)
    private var staged = 0
    private val overlap = DoubleArray(N)

    private val lRe = DoubleArray(N)
    private val lIm = DoubleArray(N)
    private val rRe = DoubleArray(N)
    private val rIm = DoubleArray(N)

    private val bins = N / 2 + 1
    private val powL = DoubleArray(bins)
    private val powR = DoubleArray(bins)
    private val cross = DoubleArray(bins)
    private val gain = DoubleArray(bins) { 1.0 }
    private val band = DoubleArray(bins) { bandWeight(it * sampleRate.toDouble() / N) }
    private val smoothing = exp(-HOP / (sampleRate * 0.05))
    private val floor = Math.pow(10.0, FLOOR_DB / 20.0)

    /**
     * Feeds [count] samples. [right] is null for mono sources. Returns whatever
     * output is ready (a multiple of [HOP] samples, delayed by [LATENCY]).
     */
    fun process(left: FloatArray, right: FloatArray?, count: Int): FloatArray {
        val out = FloatArray(((staged + count) / HOP) * HOP)
        var produced = 0
        for (i in 0 until count) {
            val l = left[i].toDouble()
            stageL[staged] = l
            stageR[staged] = right?.get(i)?.toDouble() ?: l
            staged++
            if (staged == HOP) {
                staged = 0
                frame(right != null)
                for (k in 0 until HOP) out[produced++] = overlap[k].toFloat()
                System.arraycopy(overlap, HOP, overlap, 0, N - HOP)
                java.util.Arrays.fill(overlap, N - HOP, N, 0.0)
            }
        }
        return out
    }

    private fun frame(stereo: Boolean) {
        System.arraycopy(histL, HOP, histL, 0, N - HOP)
        System.arraycopy(histR, HOP, histR, 0, N - HOP)
        System.arraycopy(stageL, 0, histL, N - HOP, HOP)
        System.arraycopy(stageR, 0, histR, N - HOP, HOP)

        val active = musicSuppression
        if (!active) {
            for (i in 0 until N) {
                lRe[i] = 0.5 * (histL[i] + histR[i]) * window[i]
                lIm[i] = 0.0
            }
            // Analysis and synthesis windows multiply to Hann, which overlap-adds to 1.
            for (i in 0 until N) overlap[i] += lRe[i] * window[i]
            return
        }

        for (i in 0 until N) {
            lRe[i] = histL[i] * window[i]
            lIm[i] = 0.0
            rRe[i] = histR[i] * window[i]
            rIm[i] = 0.0
        }
        fft.forward(lRe, lIm)
        if (stereo) fft.forward(rRe, rIm)

        val a = smoothing
        for (k in 0 until bins) {
            var target = band[k]
            if (stereo) {
                val lr = lRe[k]; val li = lIm[k]; val rr = rRe[k]; val ri = rIm[k]
                powL[k] = a * powL[k] + (1 - a) * (lr * lr + li * li)
                powR[k] = a * powR[k] + (1 - a) * (rr * rr + ri * ri)
                cross[k] = a * cross[k] + (1 - a) * (lr * rr + li * ri)
                val total = powL[k] + powR[k]
                val centred = if (total > 1e-12) (2.0 * cross[k] / total).coerceIn(0.0, 1.0) else 1.0
                // Wide stays at the floor, centre-panned passes; the square keeps the knee firm.
                val ramp = ((centred - 0.35) / 0.5).coerceIn(0.0, 1.0)
                target *= max(floor, ramp * ramp)
                // Mid channel.
                lRe[k] = 0.5 * (lr + rr)
                lIm[k] = 0.5 * (li + ri)
            }
            val previous = gain[k]
            // Open quickly on speech onsets, close more gently to avoid warbling.
            val g = if (target > previous) 0.35 * previous + 0.65 * target else 0.75 * previous + 0.25 * target
            gain[k] = g
            lRe[k] *= g
            lIm[k] *= g
        }
        for (k in 1 until N / 2) {
            lRe[N - k] = lRe[k]
            lIm[N - k] = -lIm[k]
        }
        lIm[0] = 0.0
        lIm[N / 2] = 0.0
        fft.inverse(lRe, lIm)
        for (i in 0 until N) overlap[i] += lRe[i] * window[i]
    }

    private fun bandWeight(hz: Double): Double = when {
        hz < 70.0 -> 0.05
        hz < 140.0 -> 0.05 + 0.95 * (hz - 70.0) / 70.0
        else -> 1.0
    }

    companion object {
        const val N = 512
        const val HOP = 256
        const val LATENCY = N - HOP
        const val FLOOR_DB = -15.0
    }
}
