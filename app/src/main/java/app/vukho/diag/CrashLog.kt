package app.vukho.diag

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler

object CrashLog {
    private const val FILE = "last-crash.txt"
    @Volatile
    private var appContext: Context? = null

    fun install(context: Context) {
        val app = context.applicationContext
        appContext = app
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(app, thread.name, error)
            previous?.uncaughtException(thread, error)
        }
    }

    fun handler(): CoroutineExceptionHandler = CoroutineExceptionHandler { _, error ->
        record(error)
    }

    fun record(error: Throwable) {
        val context = appContext ?: return
        write(context, Thread.currentThread().name, error)
    }

    fun read(context: Context): String? {
        val file = File(context.applicationContext.filesDir, FILE)
        if (!file.exists() || file.length() == 0L) return null
        return try {
            file.readText()
        } catch (_: Exception) {
            null
        }
    }

    fun clear(context: Context) {
        File(context.applicationContext.filesDir, FILE).delete()
    }

    private fun write(context: Context, threadName: String, error: Throwable) {
        try {
            File(context.filesDir, FILE).writeText(CrashText.format(threadName, error))
        } catch (_: Exception) {
        }
    }
}
