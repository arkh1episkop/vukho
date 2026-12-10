package app.vukho.audio.dsp

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Automatic gain for the speech sent to Gemini: quiet videos are brought up to
 * a steady level, loud ones come down a little, and a soft limiter keeps peaks
 * from clipping. Below the gate (pauses, faint hiss) the gain is frozen so
 * silence is not pumped up into noise.
 */
class Leveler(sampleRate: Int = ToSpeechRate.SPEECH_RATE) {
    private val block = sampleRate / 100
    private val attack = 1.0 - kotlin.math.exp(-0.01 / 0.15)
    private val release = 1.0 - kotlin.math.exp(-0.01 / 1.2)
    private val stepUp = 10.0.pow(UP_DB_PER_S * 0.01 / 20.0)
    private val stepDown = 10.0.pow(-DOWN_DB_PER_S * 0.01 / 20.0)
    private var envelope = 0.0
    private var gain = 1.0
    private var filled = 0
    private var sumSq = 0.0
    private var blockStartGain = 1.0
    private var targetGain = 1.0

    val currentGain: Double get() = gain

    /** Processes [samples] in place. Values are floats in -1..1. */
    fun process(samples: FloatArray, count: Int = samples.size) {
        for (i in 0 until count) {
            val x = samples[i].toDouble()
            sumSq += x * x
            filled++
            // Ramp linearly across the current 10 ms block to avoid zipper noise.
            val g = blockStartGain + (targetGain - blockStartGain) * (filled.toDouble() / block)
            samples[i] = limit(x * g).toFloat()
            if (filled == block) {
                endBlock(sqrt(sumSq / block))
                filled = 0
                sumSq = 0.0
            }
        }
    }

    private fun endBlock(rms: Double) {
        gain = targetGain
        blockStartGain = gain
        if (rms < GATE) return
        val power = rms * rms
        envelope = if (envelope == 0.0) {
            power
        } else {
            envelope + (power - envelope) * (if (power > envelope) attack else release)
        }
        val desired = (TARGET / sqrt(envelope)).coerceIn(MIN_GAIN, MAX_GAIN)
        targetGain = desired.coerceIn(gain * stepDown, gain * stepUp)
    }

    private fun limit(y: Double): Double {
        val magnitude = abs(y)
        if (magnitude <= KNEE) return y
        val over = (magnitude - KNEE) / (1.0 - KNEE)
        val shaped = KNEE + (1.0 - KNEE) * tanh(over)
        return if (y < 0) -shaped else shaped
    }

    companion object {
        /** About -18 dBFS RMS: loud and clear without living at the limiter. */
        const val TARGET = 0.125
        const val GATE = 0.004
        const val MAX_GAIN = 12.0
        const val MIN_GAIN = 0.5
        const val UP_DB_PER_S = 18.0
        const val DOWN_DB_PER_S = 60.0
        const val KNEE = 0.7
    }
}
