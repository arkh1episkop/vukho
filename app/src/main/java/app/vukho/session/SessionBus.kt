package app.vukho.session

import kotlinx.coroutines.flow.MutableStateFlow

enum class Phase { IDLE, CONNECTING, LISTENING, SPEAKING, ERROR }

data class SessionStatus(val phase: Phase = Phase.IDLE, val detail: String = "Выключено")

object SessionBus {
    val running = MutableStateFlow(false)
    val status = MutableStateFlow(SessionStatus())

    fun setRunning(value: Boolean) {
        running.value = value
    }

    fun setStatus(phase: Phase, detail: String) {
        status.value = SessionStatus(phase, detail)
    }
}
