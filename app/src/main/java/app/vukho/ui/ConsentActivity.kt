package app.vukho.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import app.vukho.capture.ConsentGate
import app.vukho.capture.ProjectionRequests
import app.vukho.service.TranslateService
import app.vukho.session.SessionBus
import app.vukho.settings.CaptureSource
import app.vukho.settings.SettingsRepository

/**
 * Stays in front while the system consent sheet is up so the foreground service
 * is started from a visible, user-initiated activity. Android 17 only allows
 * background audio from a while-in-use foreground service started that way.
 */
class ConsentActivity : ComponentActivity() {
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            afterMic()
        } else {
            deny("Без разрешения на микрофон Android не отдаёт звук приложений")
        }
    }

    private val projection = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            ConsentGate.offer(result.resultCode, data)
            startTranslate(result.resultCode, data)
        } else {
            deny("Без разрешения на захват перевод не включится")
        }
    }

    override fun onStart() {
        super.onStart()
        ConsentGate.attach(this)
    }

    override fun onDestroy() {
        ConsentGate.detach(this)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (SettingsRepository.apiKey().isBlank()) {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
            finish()
            return
        }
        val record = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
        if (record == PackageManager.PERMISSION_GRANTED) {
            afterMic()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun afterMic() {
        if (SettingsRepository.current().captureSource == CaptureSource.MICROPHONE) {
            startTranslate(null, null)
            return
        }
        projection.launch(ProjectionRequests.consentIntent(this))
    }

    private fun startTranslate(resultCode: Int?, data: Intent?) {
        val intent = Intent(this, TranslateService::class.java).setAction(TranslateService.ACTION_START)
        if (resultCode != null && data != null) {
            intent.putExtra(TranslateService.EXTRA_RESULT_CODE, resultCode)
            intent.putExtra(TranslateService.EXTRA_RESULT_DATA, data)
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun deny(message: String) {
        if (SessionBus.running.value) {
            startService(
                Intent(this, TranslateService::class.java).setAction(TranslateService.ACTION_CAPTURE_DENIED),
            )
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }
}
