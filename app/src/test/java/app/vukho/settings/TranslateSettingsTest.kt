package app.vukho.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TranslateSettingsTest {
    @Test
    fun defaultsTargetRussianPlayback() {
        val settings = TranslateSettings()
        assertEquals("ru", settings.targetLanguage)
        assertEquals("auto", settings.sourceLanguage)
        assertEquals("", settings.voiceName)
        assertEquals(CaptureSource.PLAYBACK, settings.captureSource)
        assertFalse(settings.echoTargetLanguage)
    }

    @Test
    fun sanitizeClampsAndDropsUnknownValues() {
        val messy = TranslateSettings(
            targetLanguage = "nope",
            sourceLanguage = "zz",
            voiceName = "NotAVoice",
            translationVolume = 4f,
            originalVolume = -1f,
        ).sanitized()
        assertEquals("ru", messy.targetLanguage)
        assertEquals("auto", messy.sourceLanguage)
        assertEquals("", messy.voiceName)
        assertEquals(1f, messy.translationVolume)
        assertEquals(0f, messy.originalVolume)
    }

    @Test
    fun memoryUpdateSanitizes() {
        val memory = SettingsMemory()
        memory.update { it.copy(targetLanguage = "en", translationVolume = 2f, voiceName = "Kore") }
        assertEquals("en", memory.value.targetLanguage)
        assertEquals(1f, memory.value.translationVolume)
        assertEquals("Kore", memory.value.voiceName)
    }
}
