package app.vukho.gemini

import app.vukho.settings.TranslateSettings
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import app.vukho.diag.CrashLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString

class GeminiLiveClient(
    private val listener: Listener,
) {
    interface Listener {
        fun onAudio(pcm: ByteArray)
        fun onInterrupted()
        fun onReady()
        fun onStatus(message: String, fatal: Boolean)
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CrashLog.handler())
    private val gate = Any()
    private val pending = ArrayDeque<ByteArray>()
    private var socket: WebSocket? = null
    private var generation = 0
    private var dropHandledFor = -1
    private var ready = false
    private var closed = false
    private var attempt = 0
    private var apiKey = ""
    private var settings = TranslateSettings()

    fun start(key: String, initial: TranslateSettings) {
        apiKey = key.trim()
        settings = initial.sanitized()
        closed = false
        attempt = 0
        if (apiKey.isBlank()) {
            listener.onStatus("Сначала вставьте ключ API", fatal = true)
            return
        }
        listener.onStatus("Подключение к Gemini…", fatal = false)
        connect()
    }

    fun updateSettings(next: TranslateSettings) {
        val sanitized = next.sanitized()
        val previous = settings
        settings = sanitized
        if (closed) return
        val changed = previous.targetLanguage != sanitized.targetLanguage ||
            previous.sourceLanguage != sanitized.sourceLanguage ||
            previous.voiceName != sanitized.voiceName ||
            previous.echoTargetLanguage != sanitized.echoTargetLanguage
        if (!changed) return
        attempt = 0
        listener.onStatus("Обновляю язык…", fatal = false)
        connect()
    }

    fun sendPcm(chunk: ByteArray) {
        if (chunk.isEmpty() || closed) return
        val ws: WebSocket
        synchronized(gate) {
            if (!ready || socket == null) {
                pending.addLast(chunk)
                while (pending.size > 12) pending.removeFirst()
                return
            }
            ws = socket ?: return
        }
        ws.send(LiveProtocol.buildRealtimeAudioJson(chunk))
    }

    fun stop() {
        val ws: WebSocket?
        synchronized(gate) {
            closed = true
            ready = false
            generation++
            pending.clear()
            ws = socket
            socket = null
        }
        scope.cancel()
        if (ws != null) {
            try {
                ws.send(LiveProtocol.buildAudioStreamEndJson())
            } catch (_: Exception) {
            }
            ws.close(1000, "stop")
        }
        http.dispatcher.executorService.shutdown()
        http.connectionPool.evictAll()
    }

    private fun guard(block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            listener.onStatus(app.vukho.diag.CrashText.userMessage(error), fatal = false)
        }
    }

    private fun connect() {
        if (closed || apiKey.isBlank()) return
        try {
            connectSocket()
        } catch (error: Throwable) {
            listener.onStatus(app.vukho.diag.CrashText.userMessage(error), fatal = true)
        }
    }

    private fun connectSocket() {
        val previous: WebSocket?
        val gen: Int
        synchronized(gate) {
            previous = socket
            gen = ++generation
            ready = false
            socket = null
        }
        val request = Request.Builder().url(LiveProtocol.websocketUrl(apiKey)).build()
        val created = http.newWebSocket(request, listenerFor(gen))
        synchronized(gate) {
            if (closed || gen != generation) {
                created.cancel()
                return
            }
            socket = created
        }
        previous?.close(1000, "rotate")
        scope.launch {
            delay(12_000)
            val stillWaiting = synchronized(gate) { gen == generation && !ready && !closed }
            if (stillWaiting) {
                created.cancel()
                handleDrop(gen, "setup timeout")
            }
        }
    }

    private fun listenerFor(gen: Int) = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            guard {
                if (!current(gen)) return@guard
                webSocket.send(LiveProtocol.buildSetupJson(settings))
            }
        }

        // The Live API delivers its JSON in binary frames. Ignoring them means
        // setupComplete never arrives and every session times out.
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            onMessage(webSocket, bytes.utf8())
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            guard {
                if (!current(gen)) return@guard
                if (app.vukho.BuildConfig.DEBUG && !text.contains("inlineData")) {
                    android.util.Log.d(TAG, "server: ${LiveProtocol.redact(text).take(400)}")
                }
                for (event in LiveProtocol.parseServerMessage(text)) {
                    when (event) {
                        ServerEvent.SetupComplete -> markReady(gen)
                        is ServerEvent.Audio -> listener.onAudio(event.pcm)
                        ServerEvent.Interrupted -> listener.onInterrupted()
                        is ServerEvent.GoAway -> {
                            listener.onStatus("Обновляю сессию…", fatal = false)
                            attempt = 0
                            connect()
                        }
                    }
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (!current(gen)) return
            handleDrop(gen, "$code $reason")
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (!current(gen)) return
            val reason = buildString {
                append(t.message ?: t.javaClass.simpleName)
                if (response != null) {
                    append(' ')
                    append(response.code)
                    append(' ')
                    append(response.message)
                }
            }
            handleDrop(gen, reason)
        }
    }

    private fun markReady(gen: Int) {
        val ws: WebSocket
        val queued: List<ByteArray>
        synchronized(gate) {
            if (gen != generation || closed) return
            ready = true
            attempt = 0
            dropHandledFor = -1
            ws = socket ?: return
            queued = pending.toList()
            pending.clear()
        }
        for (chunk in queued) ws.send(LiveProtocol.buildRealtimeAudioJson(chunk))
        listener.onReady()
    }

    private fun handleDrop(gen: Int, reason: String) {
        synchronized(gate) {
            if (closed || gen != generation || dropHandledFor == gen) return
            dropHandledFor = gen
            ready = false
        }
        android.util.Log.w(TAG, "Live session dropped: ${LiveProtocol.redact(reason)}")
        val problem = GeminiErrors.classify(reason)
        val message = GeminiErrors.userMessage(reason)
        if (problem != GeminiProblem.TRANSIENT) {
            listener.onStatus(message, fatal = true)
            return
        }
        listener.onStatus(message, fatal = false)
        val wait = (1_000L shl attempt.coerceAtMost(4)).coerceAtMost(15_000L)
        attempt++
        scope.launch {
            delay(wait)
            if (!closed && gen == generation) connect()
        }
    }

    private fun current(gen: Int): Boolean = !closed && gen == generation

    private companion object {
        const val TAG = "VukhoGemini"
    }
}
