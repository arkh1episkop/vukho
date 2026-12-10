package app.vukho.audio.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Streaming converter from the capture rate to 16 kHz for one channel.
 * A windowed-sinc low-pass at 7 kHz runs first so music above 8 kHz (cymbals,
 * hi-hats) does not alias down into the speech band, then a fractional-step
 * reader picks the output samples. State carries across calls, so chunk
 * boundaries are seamless.
 */
class ToSpeechRate(private val fromRate: Int, private val toRate: Int = SPEECH_RATE) {
    private val passthrough = fromRate == toRate
    private val taps: DoubleArray = if (passthrough) DoubleArray(0) else design(fromRate)
    private val history = DoubleArray(taps.size)
    private var cursor = 0
    private val step = fromRate.toDouble() / toRate
    private var position = 0.0
    private var previous = 0.0

    init {
        require(fromRate > 0 && toRate > 0)
    }

    fun process(input: FloatArray, count: Int = input.size): FloatArray {
        if (passthrough) return input.copyOf(count)
        if (count <= 0) return FloatArray(0)
        val filtered = DoubleArray(count)
        for (i in 0 until count) filtered[i] = filter(input[i].toDouble())
        val out = FloatArray(((count + 2) / step).toInt() + 2)
        var produced = 0
        val last = count - 1
        while (position < last) {
            val base = kotlin.math.floor(position).toInt()
            val fraction = position - base
            val a = if (base < 0) previous else filtered[base]
            val b = filtered[base + 1]
            out[produced++] = (a + (b - a) * fraction).toFloat()
            position += step
        }
        position -= count
        previous = filtered[last]
        return out.copyOf(produced)
    }

    private fun filter(sample: Double): Double {
        history[cursor] = sample
        var acc = 0.0
        var index = cursor
        for (tap in taps) {
            acc += tap * history[index]
            index = if (index == 0) history.size - 1 else index - 1
        }
        cursor = if (cursor == history.size - 1) 0 else cursor + 1
        return acc
    }

    companion object {
        const val SPEECH_RATE = 16_000
        private const val CUTOFF_HZ = 7_000.0
        private const val TAPS = 63

        private fun design(rate: Int): DoubleArray {
            val fc = CUTOFF_HZ / rate
            val middle = (TAPS - 1) / 2.0
            val raw = DoubleArray(TAPS) { n ->
                val x = n - middle
                val sinc = if (x == 0.0) 2.0 * fc else sin(2.0 * PI * fc * x) / (PI * x)
                val blackman = 0.42 - 0.5 * cos(2.0 * PI * n / (TAPS - 1)) + 0.08 * cos(4.0 * PI * n / (TAPS - 1))
                sinc * blackman
            }
            val sum = raw.sum()
            return DoubleArray(TAPS) { raw[it] / sum }
        }
    }
}
