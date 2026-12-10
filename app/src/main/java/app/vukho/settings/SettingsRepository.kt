package app.vukho.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object SettingsRepository {
    private lateinit var prefs: SharedPreferences
    private var secure: SharedPreferences? = null
    private var memoryKey: String? = null

    val settings = MutableStateFlow(TranslateSettings())
    private val keyState = MutableStateFlow("")
    val apiKeyFlow: StateFlow<String> = keyState

    @Volatile
    var secureError: String? = null
        private set

    @Volatile
    private var ready = false

    fun init(context: Context) {
        if (ready) return
        synchronized(this) {
            if (ready) return
            val app = context.applicationContext
            prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            secure = openSecure(app)
            settings.value = read()
            keyState.value = secure?.getString(KEY_API, null) ?: memoryKey.orEmpty()
            ready = true
        }
    }

    fun current(): TranslateSettings = if (ready) settings.value else TranslateSettings()

    fun apiKey(): String = if (ready) keyState.value else ""

    fun setApiKey(value: String) {
        if (!ready) return
        val trimmed = value.trim()
        val store = secure
        if (store != null) {
            store.edit().putString(KEY_API, trimmed).apply()
        } else {
            memoryKey = trimmed
        }
        keyState.value = trimmed
    }

    fun update(block: (TranslateSettings) -> TranslateSettings) {
        if (!ready) return
        synchronized(this) {
            val next = block(settings.value).sanitized()
            settings.value = next
            prefs.edit()
                .putString(KEY_TARGET, next.targetLanguage)
                .putString(KEY_SOURCE, next.sourceLanguage)
                .putString(KEY_VOICE, next.voiceName)
                .putFloat(KEY_TVOL, next.translationVolume)
                .putFloat(KEY_OVOL, next.originalVolume)
                .putString(KEY_CAPTURE, next.captureSource.name)
                .putBoolean(KEY_ECHO, next.echoTargetLanguage)
                .putBoolean(KEY_MUSIC, next.suppressMusic)
                .apply()
        }
    }

    fun overlayPosition(): Pair<Int, Int>? {
        if (!ready || !prefs.contains(KEY_X) || !prefs.contains(KEY_Y)) return null
        return prefs.getInt(KEY_X, 0) to prefs.getInt(KEY_Y, 0)
    }

    fun setOverlayPosition(x: Int, y: Int) {
        if (!ready) return
        prefs.edit().putInt(KEY_X, x).putInt(KEY_Y, y).apply()
    }

    private fun read(): TranslateSettings {
        val capture = runCatching {
            CaptureSource.valueOf(prefs.getString(KEY_CAPTURE, CaptureSource.PLAYBACK.name)!!)
        }.getOrDefault(CaptureSource.PLAYBACK)
        return TranslateSettings(
            targetLanguage = prefs.getString(KEY_TARGET, "ru").orEmpty(),
            sourceLanguage = prefs.getString(KEY_SOURCE, "auto").orEmpty(),
            voiceName = prefs.getString(KEY_VOICE, "").orEmpty(),
            translationVolume = prefs.getFloat(KEY_TVOL, 1f),
            originalVolume = prefs.getFloat(KEY_OVOL, 0.4f),
            captureSource = capture,
            echoTargetLanguage = prefs.getBoolean(KEY_ECHO, false),
            suppressMusic = prefs.getBoolean(KEY_MUSIC, true),
        ).sanitized()
    }

    private fun openSecure(context: Context): SharedPreferences? {
        return try {
            createSecure(context)
        } catch (_: Throwable) {
            context.deleteSharedPreferences(SECURE)
            try {
                createSecure(context)
            } catch (_: Throwable) {
                secureError = "Не удалось открыть Keystore. Ключ сохранится только до закрытия приложения."
                null
            }
        }
    }

    private fun createSecure(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            SECURE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private const val PREFS = "vukho_settings"
    private const val SECURE = "vukho_secure"
    private const val KEY_API = "api_key"
    private const val KEY_TARGET = "target"
    private const val KEY_SOURCE = "source_lang"
    private const val KEY_VOICE = "voice"
    private const val KEY_TVOL = "tvol"
    private const val KEY_OVOL = "ovol"
    private const val KEY_CAPTURE = "capture"
    private const val KEY_ECHO = "echo"
    private const val KEY_MUSIC = "suppress_music"
    private const val KEY_X = "overlay_x"
    private const val KEY_Y = "overlay_y"
}
