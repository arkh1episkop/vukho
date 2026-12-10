package app.vukho.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.vukho.R
import app.vukho.diag.CrashLog
import app.vukho.service.TranslateService
import app.vukho.session.SessionBus
import app.vukho.settings.SettingsRepository
import app.vukho.tile.TranslateTileService
import app.vukho.ui.theme.Ios
import app.vukho.ui.theme.Type
import app.vukho.ui.theme.VukhoTheme

class MainActivity : ComponentActivity() {
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            VukhoTheme {
                var crash by remember { mutableStateOf(CrashLog.read(this)) }
                if (crash != null) {
                    CrashScreen(text = crash!!) {
                        CrashLog.clear(this)
                        crash = null
                    }
                    return@VukhoTheme
                }
                var permissions by remember { mutableStateOf(readPermissions()) }
                val lifecycle = LocalLifecycleOwner.current
                DisposableEffect(lifecycle) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) permissions = readPermissions()
                    }
                    lifecycle.lifecycle.addObserver(observer)
                    onDispose { lifecycle.lifecycle.removeObserver(observer) }
                }
                Box(Modifier.fillMaxSize().background(Ios.bg), contentAlignment = Alignment.TopCenter) {
                    Column(
                        Modifier
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .safeDrawingPadding()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 28.dp),
                    ) {
                        TextBlock(
                            "В ухо",
                            Type.largeTitle,
                            Modifier.padding(start = 28.dp, end = 28.dp, top = 12.dp),
                        )
                        TextBlock(
                            "Перевод звука телефона в наушники",
                            Type.footer,
                            Modifier.padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 8.dp),
                        )
                        SettingsPane(
                            compact = false,
                            handleSystemBack = true,
                            permissions = permissions,
                            onStartStop = ::toggle,
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onRequestOverlay = ::openOverlaySettings,
                            onRequestMic = { microphone.launch(Manifest.permission.RECORD_AUDIO) },
                            onAddTile = ::addTile,
                            onRequestVolumeSplit = ::openAccessibilitySettings,
                        )
                    }
                }
            }
        }
    }

    private fun toggle() {
        if (SessionBus.running.value) {
            startService(Intent(this, TranslateService::class.java).setAction(TranslateService.ACTION_STOP))
            return
        }
        if (SettingsRepository.apiKey().isBlank()) {
            Toast.makeText(this, "Сначала вставьте ключ из Google AI Studio", Toast.LENGTH_LONG).show()
            return
        }
        startActivity(Intent(this, ConsentActivity::class.java))
    }

    private fun openOverlaySettings() {
        val withPackage = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName"),
        )
        try {
            startActivity(withPackage)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    private fun openAccessibilitySettings() {
        Toast.makeText(
            this,
            "Найдите «В ухо: раздельная громкость» и включите. Если включить нельзя: О приложении → ⋮ → Разрешить ограниченные настройки.",
            Toast.LENGTH_LONG,
        ).show()
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun addTile() {
        if (Build.VERSION.SDK_INT < 33) {
            Toast.makeText(
                this,
                "Откройте шторку, нажмите карандаш и перетащите «В ухо».",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        val statusBar = getSystemService(android.app.StatusBarManager::class.java)
        statusBar.requestAddTileService(
            ComponentName(this, TranslateTileService::class.java),
            getString(R.string.tile_label),
            android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_stat),
            mainExecutor,
        ) { result ->
            val message = when (result) {
                android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Плитка добавлена"
                android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Плитка уже в шторке"
                else -> "Плитку не добавили. Откройте шторку, нажмите карандаш и найдите «В ухо»."
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun readPermissions(): PermissionState {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return PermissionState(
            notifications = notificationsGranted,
            overlay = Settings.canDrawOverlays(this),
            microphone = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
            volumeSplit = app.vukho.a11y.VolumeSplitService.isEnabled(this),
        )
    }
}
