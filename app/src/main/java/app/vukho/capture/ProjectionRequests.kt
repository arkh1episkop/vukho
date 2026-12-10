package app.vukho.capture

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build

/**
 * Pixel 11 Pro (Android 17) shows a screen-share sheet. Audio is a separate toggle,
 * and a single-app choice does not include every other app's playback.
 * Ask for the audio toggle and preselect the whole display.
 */
object ProjectionRequests {
    fun consentIntent(context: Context): Intent {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return manager.createScreenCaptureIntent()
        }
        return manager.createScreenCaptureIntent(config())
    }

    private fun config(): MediaProjectionConfig {
        if (Build.VERSION.SDK_INT >= 35) {
            try {
                return modern()
            } catch (_: Throwable) {
                // Builder arrived after API 34. Older releases only know the display preset.
            }
        }
        return MediaProjectionConfig.createConfigForDefaultDisplay()
    }

    private fun modern(): MediaProjectionConfig {
        return MediaProjectionConfig.Builder()
            .setAudioRequested(true)
            .setSourceEnabled(MediaProjectionConfig.PROJECTION_SOURCE_DISPLAY, true)
            .setSourceEnabled(MediaProjectionConfig.PROJECTION_SOURCE_APP, true)
            .setSourceEnabled(MediaProjectionConfig.PROJECTION_SOURCE_APP_CONTENT, false)
            .setInitiallySelectedSource(MediaProjectionConfig.PROJECTION_SOURCE_DISPLAY)
            .setRequesterHint("Перевод звука приложений")
            .build()
    }
}
