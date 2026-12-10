package app.vukho.audio

/**
 * Stock Android has no API to lower one app's volume while leaving another stream alone.
 * [shouldAttenuate] is the "original volume" slider: 100% means we only ask other apps to duck.
 */
object VolumeScale {
    fun shouldAttenuate(fraction: Float): Boolean = fraction.coerceIn(0f, 1f) < 0.999f

    fun targetIndex(current: Int, max: Int, fraction: Float): Int {
        val safeMax = max.coerceAtLeast(0)
        val base = current.coerceIn(0, safeMax)
        val scaled = fraction.coerceIn(0f, 1f)
        if (!shouldAttenuate(scaled)) return base
        val target = (base * scaled).toDouble().let { kotlin.math.round(it).toInt() }.coerceIn(0, safeMax)
        // Any setting above zero keeps the original audible, even at low starting volume.
        return if (scaled > 0f && base > 0) target.coerceAtLeast(1) else target
    }
}
