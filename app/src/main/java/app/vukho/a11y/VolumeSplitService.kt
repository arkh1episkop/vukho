package app.vukho.a11y

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent

/**
 * Does nothing except exist. While an accessibility service that sets
 * FLAG_ENABLE_ACCESSIBILITY_VOLUME is enabled, Android gives STREAM_ACCESSIBILITY
 * its own volume instead of aliasing it to STREAM_MUSIC. That is the only stock
 * way to turn the original down without taking the translation down with it.
 * It subscribes to no events and never reads the screen.
 */
class VolumeSplitService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val ours = ComponentName(context, VolumeSplitService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
        }
    }
}
