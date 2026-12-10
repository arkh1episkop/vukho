package app.vukho.service

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.vukho.audio.AudioPump
import app.vukho.audio.MicCapturer
import app.vukho.audio.MusicVolumeGuard
import app.vukho.audio.PlaybackCapturer
import app.vukho.audio.TranslationPlayer
import app.vukho.capture.ConsentGate
import app.vukho.diag.CrashLog
import app.vukho.diag.CrashText
import app.vukho.gemini.GeminiLiveClient
import app.vukho.settings.CaptureSource
import app.vukho.settings.SettingsRepository
import app.vukho.session.Phase
import app.vukho.session.SessionBus
import app.vukho.tile.TileRefresher
import app.vukho.ui.ConsentActivity
import android.Manifest
import android.app.Service
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class TranslateService : Service() {
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CrashLog.handler(),
    )
    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var projectionClosed = false
    private var pump: AudioPump? = null
    private var player: TranslationPlayer? = null
    private var gemini: GeminiLiveClient? = null
    private var overlay: OverlayWindow? = null
    private var volume: MusicVolumeGuard? = null
    private var wake: PowerManager.WakeLock? = null
    private var settingsJob: Job? = null
    private var speakJob: Job? = null
    private var activeSource: CaptureSource? = null
    private var appliedSource: CaptureSource? = null
    private var session = false
    private var foreground = false
    private var shuttingDown = false
    private var lastNotice = ""
    private var consentAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            when (intent?.action) {
                ACTION_STOP -> shutdown()
                ACTION_CAPTURE_DENIED -> onCaptureDenied()
                ACTION_START -> {
                    if (!session) startSession(intent) else acceptRestart(intent)
                }
                else -> if (!session) shutdown()
            }
        } catch (error: Throwable) {
            CrashLog.record(error)
            if (!foreground) {
                enterForeground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION, "Сбой запуска")
            }
            ConsentGate.release()
            if (foreground) {
                setStatus(Phase.ERROR, CrashText.userMessage(error))
                shutdown()
            } else {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        shutdown()
        scope.cancel()
        super.onDestroy()
    }

    private fun startSession(intent: Intent) {
        val settings = SettingsRepository.current()
        val key = SettingsRepository.apiKey()
        if (key.isBlank()) {
            enterForeground(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION, "Нет ключа API")
            ConsentGate.release()
            fail("Сначала вставьте ключ API")
            return
        }
        val type = foregroundType(settings.captureSource)
        if (!enterForeground(type, "Подключение…")) {
            val fallback = if (type == ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION && hasMicPermission()) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            if (fallback == type || !enterForeground(fallback, "Подключение…")) {
                ConsentGate.release()
                Toast.makeText(this, "Система не дала запустить перевод", Toast.LENGTH_LONG).show()
                stopSelf()
                return
            }
        }
        ConsentGate.release()
        session = true
        shuttingDown = false
        try {
            acquireWake()
            player = TranslationPlayer().also {
                it.start()
                it.setUserVolume(settings.translationVolume)
            }
            volume = MusicVolumeGuard(this) { paused -> player?.setPaused(paused) }
                .also { it.engage(settings.originalVolume) }
            gemini = GeminiLiveClient(geminiListener()).also { it.start(key, settings) }
            if (!attachSource(settings.captureSource, intent)) return
            showOverlay()
        } catch (error: Throwable) {
            CrashLog.record(error)
            fail(CrashText.userMessage(error))
            return
        }
        SessionBus.setRunning(true)
        refreshTile()
        appliedSource = settings.captureSource
        settingsJob = scope.launch {
            SettingsRepository.settings.collect { incoming ->
                player?.setUserVolume(incoming.translationVolume)
                volume?.apply(incoming.originalVolume)
                gemini?.updateSettings(incoming)
                if (incoming.captureSource != appliedSource) {
                    appliedSource = incoming.captureSource
                    onSourceChanged(incoming.captureSource)
                }
            }
        }
    }

    private fun acceptRestart(intent: Intent) {
        val settings = SettingsRepository.current()
        if (settings.captureSource == CaptureSource.MICROPHONE) {
            switchToMic()
            return
        }
        val (code, data) = projectionGrant(intent)
        if (code != Activity.RESULT_OK || data == null) return
        // A running mic session is a microphone-type service. Android refuses a
        // MediaProjection until the service carries the mediaProjection type.
        val type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
            (if (hasMicPermission()) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        if (!promote(type)) return
        val created = obtainProjection(code, data)
        if (created == null) {
            setStatus(Phase.ERROR, "Захват звука не запустился")
            return
        }
        swapProjection(created)
        switchToPlayback()
    }

    private fun attachSource(source: CaptureSource, intent: Intent): Boolean {
        return when (source) {
            CaptureSource.MICROPHONE -> {
                if (!hasMicPermission()) {
                    fail("Нет доступа к микрофону")
                    false
                } else {
                    switchToMic()
                    true
                }
            }
            CaptureSource.PLAYBACK -> {
                val (code, data) = projectionGrant(intent)
                if (code != Activity.RESULT_OK || data == null) {
                    fail("Нет разрешения на захват звука")
                    false
                } else {
                    val created = obtainProjection(code, data)
                    if (created == null) {
                        fail("Захват звука не запустился")
                        false
                    } else {
                        swapProjection(created)
                        switchToPlayback()
                        true
                    }
                }
            }
        }
    }

    private fun onSourceChanged(source: CaptureSource) {
        if (source == activeSource) return
        when (source) {
            CaptureSource.MICROPHONE -> {
                if (hasMicPermission()) switchToMic() else launchConsent()
            }
            CaptureSource.PLAYBACK -> {
                if (projection != null) switchToPlayback() else launchConsent()
            }
        }
    }

    private fun onCaptureDenied() {
        if (!session) return
        val actual = activeSource ?: CaptureSource.PLAYBACK
        SettingsRepository.update { it.copy(captureSource = actual) }
        setStatus(Phase.LISTENING, "Разрешение не дали, источник прежний")
    }

    private fun switchToMic() {
        if (!hasMicPermission()) {
            launchConsent()
            return
        }
        promote(ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        pump?.stop()
        pump = MicCapturer(::onPcm, ::onPumpError, ::musicSuppression).also { it.start() }
        activeSource = CaptureSource.MICROPHONE
    }

    private fun switchToPlayback() {
        val current = projection ?: return
        try {
            promote(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            pump?.stop()
            pump = PlaybackCapturer(current, ::onPcm, ::onPumpError, ::musicSuppression).also { it.start() }
            activeSource = CaptureSource.PLAYBACK
        } catch (error: Throwable) {
            val needsMic = error.message.orEmpty().contains("microphone", ignoreCase = true)
            if (needsMic && hasMicPermission()) {
                try {
                    promote(
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                    )
                    pump = PlaybackCapturer(current, ::onPcm, ::onPumpError, ::musicSuppression).also { it.start() }
                    activeSource = CaptureSource.PLAYBACK
                    return
                } catch (retry: Throwable) {
                    CrashLog.record(retry)
                }
            }
            CrashLog.record(error)
            setStatus(Phase.ERROR, CrashText.userMessage(error))
        }
    }

    private fun swapProjection(created: MediaProjection) {
        val previous = projection
        val previousCallback = projectionCallback
        if (previous != null && previousCallback != null) {
            previous.unregisterCallback(previousCallback)
        }
        projectionClosed = false
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                projectionClosed = true
                shutdown()
            }
        }
        try {
            created.registerCallback(callback, main)
        } catch (error: RuntimeException) {
            CrashLog.record(error)
            try {
                created.stop()
            } catch (_: RuntimeException) {
            }
            setStatus(Phase.ERROR, "Не удалось подключить захват звука")
            return
        }
        projectionCallback = callback
        projection = created
        if (previous != null && previous !== created) {
            try {
                previous.stop()
            } catch (_: Exception) {
            }
        }
    }

    private fun musicSuppression(): Boolean = SettingsRepository.current().suppressMusic

    private fun onPcm(chunk: ByteArray) {
        if (app.vukho.BuildConfig.DEBUG) inLevel.add(chunk, "sent")
        gemini?.sendPcm(chunk)
    }

    private fun onPumpError(message: String) {
        main.post { setStatus(Phase.ERROR, message) }
    }

    private fun geminiListener() = object : GeminiLiveClient.Listener {
        override fun onAudio(pcm: ByteArray) {
            if (app.vukho.BuildConfig.DEBUG) logLevel(pcm)
            player?.enqueue(pcm)
            main.post { markSpeaking() }
        }

        override fun onInterrupted() {
            player?.flush()
        }

        override fun onReady() {
            main.post { setStatus(Phase.LISTENING, "Слушаю") }
        }

        override fun onStatus(message: String, fatal: Boolean) {
            main.post {
                if (fatal) setStatus(Phase.ERROR, message) else setStatus(Phase.CONNECTING, message)
            }
        }
    }

    private val inLevel = LevelMeter(32_000)
    private val outLevel = LevelMeter(48_000)

    private fun logLevel(pcm: ByteArray) = outLevel.add(pcm, "received")

    private fun markSpeaking() {
        if (SessionBus.status.value.phase == Phase.ERROR) return
        setStatus(Phase.SPEAKING, "Перевожу")
        speakJob?.cancel()
        speakJob = scope.launch {
            delay(450)
            if (SessionBus.status.value.phase == Phase.SPEAKING) {
                setStatus(Phase.LISTENING, "Слушаю")
            }
        }
    }

    private fun showOverlay() {
        if (!android.provider.Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Нет права «Поверх других окон» — пузырь скрыт, перевод идёт",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        try {
            overlay = OverlayWindow(
                context = this,
                onStartStop = { shutdown() },
                onOpenApp = {
                    try {
                        startActivity(
                            Intent(this, app.vukho.ui.MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (error: Throwable) {
                        CrashLog.record(error)
                    }
                },
            ).also { it.show() }
        } catch (error: Throwable) {
            CrashLog.record(error)
            overlay = null
            setStatus(Phase.LISTENING, "Пузырь не показался. Остановить можно из уведомления.")
        }
    }

    private fun enterForeground(type: Int, text: String): Boolean {
        return try {
            ServiceCompat.startForeground(this, Notifications.ID, Notifications.build(this, text), type)
            foreground = true
            true
        } catch (error: Throwable) {
            CrashLog.record(error)
            false
        }
    }

    private fun projectionGrant(intent: Intent): Pair<Int, Intent?> {
        val held = ConsentGate.consume()
        if (held != null) return held.code to held.data
        return intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) to intent.parcelableIntent(EXTRA_RESULT_DATA)
    }

    private fun obtainProjection(code: Int, data: Intent): MediaProjection? {
        val manager = getSystemService(MediaProjectionManager::class.java)
        return try {
            manager.getMediaProjection(code, data)
        } catch (error: RuntimeException) {
            CrashLog.record(error)
            null
        }
    }

    private fun launchConsent() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - consentAt < 1_500) return
        consentAt = now
        try {
            startActivity(
                Intent(this, ConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
            Toast.makeText(this, "Откройте приложение и включите перевод ещё раз", Toast.LENGTH_LONG).show()
        }
    }

    private fun promote(type: Int): Boolean {
        if (!foreground) return false
        return try {
            ServiceCompat.startForeground(
                this,
                Notifications.ID,
                Notifications.build(this, lastNotice.ifBlank { "Перевод" }),
                type,
            )
            true
        } catch (error: Exception) {
            CrashLog.record(error)
            setStatus(Phase.ERROR, "Не удалось сменить источник звука")
            false
        }
    }

    private fun setStatus(phase: Phase, detail: String) {
        SessionBus.setStatus(phase, detail)
        publish(detail)
        refreshTile()
    }

    private fun publish(text: String) {
        if (!foreground || text == lastNotice) return
        lastNotice = text
        getSystemService(NotificationManager::class.java).notify(Notifications.ID, Notifications.build(this, text))
    }

    private fun fail(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        shutdown()
        SessionBus.setStatus(Phase.ERROR, message)
    }

    private fun shutdown() {
        if (shuttingDown) return
        shuttingDown = true
        session = false
        settingsJob?.cancel()
        speakJob?.cancel()
        pump?.stop()
        pump = null
        gemini?.stop()
        gemini = null
        player?.stop()
        player = null
        volume?.release()
        volume = null
        overlay?.hide()
        overlay = null
        releaseWake()
        val current = projection
        val callback = projectionCallback
        projection = null
        projectionCallback = null
        if (current != null && callback != null) {
            current.unregisterCallback(callback)
        }
        if (current != null && !projectionClosed) {
            projectionClosed = true
            try {
                current.stop()
            } catch (_: Exception) {
            }
        }
        activeSource = null
        SessionBus.setRunning(false)
        SessionBus.setStatus(Phase.IDLE, "Выключено")
        refreshTile()
        if (foreground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            foreground = false
        }
        stopSelf()
    }

    private fun acquireWake() {
        val power = getSystemService(PowerManager::class.java)
        val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "vukho:translate")
        lock.setReferenceCounted(false)
        lock.acquire(6 * 60 * 60 * 1000L)
        wake = lock
    }

    private fun releaseWake() {
        val lock = wake ?: return
        if (lock.isHeld) lock.release()
        wake = null
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun refreshTile() {
        TileRefresher.refresh(this)
    }

    private fun foregroundType(source: CaptureSource): Int = when (source) {
        CaptureSource.MICROPHONE -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        CaptureSource.PLAYBACK -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
    }

    companion object {
        const val ACTION_START = "app.vukho.START"
        const val ACTION_STOP = "app.vukho.STOP"
        const val ACTION_CAPTURE_DENIED = "app.vukho.CAPTURE_DENIED"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
    }
}

internal fun Intent.parcelableIntent(key: String): Intent? =
    if (Build.VERSION.SDK_INT >= 33) {
        getParcelableExtra(key, Intent::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(key)
    }

/** Debug only: logs the RMS of 16-bit PCM about once a second. */
private class LevelMeter(private val bytesPerSecond: Int) {
    private var bytes = 0L
    private var sum = 0.0

    fun add(pcm: ByteArray, label: String) {
        var i = 0
        while (i + 1 < pcm.size) {
            val sample = (pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)
            sum += sample.toDouble() * sample
            i += 2
        }
        bytes += pcm.size
        if (bytes >= bytesPerSecond) {
            val rms = kotlin.math.sqrt(sum / (bytes / 2))
            android.util.Log.d("VukhoAudio", "$label ${bytes}B rms=${rms.toInt()}")
            bytes = 0
            sum = 0.0
        }
    }
}
