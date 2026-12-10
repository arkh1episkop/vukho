package app.vukho.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import app.vukho.a11y.VolumeSplitService
import app.vukho.session.SessionBus

/**
 * Translation plays on STREAM_ACCESSIBILITY. On stock Android that stream is an
 * alias of STREAM_MUSIC, so turning "media" down turns the translation down too.
 * It only gets its own volume while [VolumeSplitService] is enabled.
 *
 * With the split: the original slider lowers STREAM_MUSIC, the translation keeps
 * its level. Without it we never touch STREAM_MUSIC (that would silence everything)
 * and rely on the system ducking other apps while we hold audio focus.
 */
class MusicVolumeGuard(
    context: Context,
    private val onPaused: (Boolean) -> Unit,
) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var savedMusic: Int? = null
    private var focus: AudioFocusRequest? = null

    fun engage(originalFraction: Float) {
        requestFocus()
        if (split()) matchAccessibilityToMusic()
        apply(originalFraction)
    }

    fun apply(originalFraction: Float) {
        if (!split() || !VolumeScale.shouldAttenuate(originalFraction)) {
            restoreMusic()
            return
        }
        if (savedMusic == null) {
            val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            savedMusic = current
            prefs.edit().putInt(KEY_SAVED, current).putBoolean(KEY_PENDING, true).apply()
        }
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        setStream(AudioManager.STREAM_MUSIC, VolumeScale.targetIndex(savedMusic ?: 0, max, originalFraction))
    }

    fun release() {
        abandonFocus()
        restoreMusic()
        restoreAccessibility()
    }

    private fun split(): Boolean = VolumeSplitService.isEnabled(app)

    private fun requestFocus() {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(false)
            // Focus loss is ignored on purpose. The video we translate takes focus
            // the moment it starts playing; muting on that loss silenced every
            // translation while the source was audible.
            .setOnAudioFocusChangeListener({ _ -> onPaused(false) }, Handler(Looper.getMainLooper()))
            .build()
        focus = request
        audio.requestAudioFocus(request)
    }

    private fun abandonFocus() {
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }

    /**
     * Once split, the translation stream keeps whatever level it had before, often
     * lower than media. Start it at the user's current media loudness instead.
     */
    private fun matchAccessibilityToMusic() {
        val accMax = audio.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
        val accNow = audio.getStreamVolume(AudioManager.STREAM_ACCESSIBILITY)
        val musicMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val music = savedMusic ?: audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val wanted = kotlin.math.ceil(music.toDouble() / musicMax * accMax).toInt().coerceIn(1, accMax)
        if (wanted <= accNow) return
        if (!prefs.contains(KEY_ACC)) prefs.edit().putInt(KEY_ACC, accNow).apply()
        setStream(AudioManager.STREAM_ACCESSIBILITY, wanted)
    }

    private fun restoreMusic() {
        val saved = savedMusic ?: if (prefs.getBoolean(KEY_PENDING, false)) prefs.getInt(KEY_SAVED, -1) else -1
        if (saved >= 0) setStream(AudioManager.STREAM_MUSIC, saved)
        savedMusic = null
        prefs.edit().remove(KEY_SAVED).putBoolean(KEY_PENDING, false).apply()
    }

    private fun restoreAccessibility() {
        if (!prefs.contains(KEY_ACC)) return
        setStream(AudioManager.STREAM_ACCESSIBILITY, prefs.getInt(KEY_ACC, 0))
        prefs.edit().remove(KEY_ACC).apply()
    }

    private fun setStream(stream: Int, value: Int) {
        try {
            val max = audio.getStreamMaxVolume(stream)
            audio.setStreamVolume(stream, value.coerceIn(0, max), 0)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        private const val PREFS = "vukho_volume"
        private const val KEY_SAVED = "saved_music"
        private const val KEY_PENDING = "pending"
        private const val KEY_ACC = "saved_acc"

        fun restoreIfIdle(context: Context) {
            if (SessionBus.running.value) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_PENDING, false) && !prefs.contains(KEY_ACC)) return
            val audio = context.applicationContext.getSystemService(AudioManager::class.java)
            if (prefs.getBoolean(KEY_PENDING, false)) {
                val saved = prefs.getInt(KEY_SAVED, -1)
                if (saved >= 0) {
                    try {
                        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, saved.coerceIn(0, max), 0)
                    } catch (_: SecurityException) {
                    }
                }
            }
            if (prefs.contains(KEY_ACC)) {
                try {
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_ACCESSIBILITY)
                    audio.setStreamVolume(
                        AudioManager.STREAM_ACCESSIBILITY,
                        prefs.getInt(KEY_ACC, 0).coerceIn(0, max),
                        0,
                    )
                } catch (_: SecurityException) {
                }
            }
            prefs.edit().clear().apply()
        }
    }
}
