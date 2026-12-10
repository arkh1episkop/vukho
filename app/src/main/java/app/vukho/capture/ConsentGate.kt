package app.vukho.capture

import android.app.Activity
import android.content.Intent

/**
 * Holds the screen-capture result in memory and keeps the consent activity
 * resumed until the foreground service has started. Parceling that intent, or
 * finishing the activity first, is what Android 17 rejects on Pixel.
 */
object ConsentGate {
    data class Grant(val code: Int, val data: Intent)

    @Volatile
    private var activity: Activity? = null

    @Volatile
    private var grant: Grant? = null

    fun attach(host: Activity) {
        activity = host
    }

    fun detach(host: Activity) {
        if (activity === host) activity = null
    }

    fun offer(code: Int, data: Intent) {
        grant = Grant(code, data)
    }

    fun consume(): Grant? {
        val current = grant
        grant = null
        return current
    }

    fun release() {
        val host = activity ?: return
        host.runOnUiThread {
            if (!host.isFinishing) host.finish()
        }
    }
}
