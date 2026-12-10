package app.vukho.diag

import java.io.PrintWriter
import java.io.StringWriter

object CrashText {
    fun format(threadName: String, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return "thread: $threadName\n$trace"
    }

    fun userMessage(error: Throwable): String {
        val raw = error.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            "record_audio" in lower || "microphone" in lower ->
                "Нет доступа к микрофону. Разрешите его и включите перевод снова."
            "mediaprojection" in lower || "media projection" in lower || "project_media" in lower ->
                "Система не разрешила захват. Включите перевод снова и выберите весь экран со звуком."
            "foreground" in lower && "service" in lower ->
                "Служба перевода не успела запуститься. Включите её ещё раз из приложения."
            "system_alert_window" in lower || "badtoken" in lower || "overlay" in lower ->
                "Пузырь не показался. Перевод можно остановить из уведомления."
            else -> "Сбой: ${error.javaClass.simpleName}. ${raw.take(160)}".trim()
        }
    }
}
