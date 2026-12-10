package app.vukho.settings

import app.vukho.gemini.Languages
import app.vukho.gemini.Voices

enum class CaptureSource(val label: String) {
    PLAYBACK("Звук телефона"),
    MICROPHONE("Микрофон"),
}

data class TranslateSettings(
    val targetLanguage: String = "ru",
    val sourceLanguage: String = "auto",
    val voiceName: String = "",
    val translationVolume: Float = 1f,
    val originalVolume: Float = 0.4f,
    val captureSource: CaptureSource = CaptureSource.PLAYBACK,
    val echoTargetLanguage: Boolean = false,
    /** Turn wide-panned music and effects down before the audio reaches Gemini. */
    val suppressMusic: Boolean = true,
) {
    fun sanitized(): TranslateSettings {
        val target = if (Languages.find(targetLanguage) != null) targetLanguage else "ru"
        val source = when {
            sourceLanguage == "auto" -> "auto"
            Languages.find(sourceLanguage) != null -> sourceLanguage
            else -> "auto"
        }
        val voice = if (voiceName.isBlank() || voiceName in Voices.allowed) voiceName else ""
        return copy(
            targetLanguage = target,
            sourceLanguage = source,
            voiceName = voice,
            translationVolume = translationVolume.coerceIn(0f, 1f),
            originalVolume = originalVolume.coerceIn(0f, 1f),
        )
    }
}

class SettingsMemory(initial: TranslateSettings = TranslateSettings()) {
    var value: TranslateSettings = initial.sanitized()
        private set

    fun update(block: (TranslateSettings) -> TranslateSettings) {
        value = block(value).sanitized()
    }
}
