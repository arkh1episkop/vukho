package app.vukho.gemini

import app.vukho.settings.TranslateSettings
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveProtocolTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun setupUsesLiveTranslateModel() {
        val root = json.parseToJsonElement(LiveProtocol.buildSetupJson(TranslateSettings())).jsonObject
        val setup = root.getValue("setup").jsonObject
        assertEquals("models/gemini-4-live-translate", setup.getValue("model").jsonPrimitive.content)
        val generation = setup.getValue("generationConfig").jsonObject
        val translation = generation.getValue("translationConfig").jsonObject
        assertEquals("ru", translation.getValue("targetLanguageCode").jsonPrimitive.content)
        assertEquals("false", translation.getValue("echoTargetLanguage").jsonPrimitive.content)
        assertFalse(generation.containsKey("speechConfig"))
        assertFalse(setup.containsKey("inputAudioTranscription"))
        assertFalse(setup.containsKey("tools"))
        val text = setup.getValue("systemInstruction").jsonObject
            .getValue("parts").jsonArray.first().jsonObject.getValue("text").jsonPrimitive.content
        assertTrue(text.contains("Russian"))
        assertTrue(text.contains("Do not answer"))
        assertTrue(text.contains("stay silent"))
        assertFalse(text.contains("AIza"))
    }

    @Test
    fun voiceAndSourceHintAreOptional() {
        val settings = TranslateSettings(sourceLanguage = "en", voiceName = "Kore", echoTargetLanguage = true)
        val setup = json.parseToJsonElement(LiveProtocol.buildSetupJson(settings))
            .jsonObject.getValue("setup").jsonObject
        val codes = setup.getValue("inputAudioTranscription").jsonObject
            .getValue("languageCodes").jsonArray
        assertEquals("en", codes.first().jsonPrimitive.content)
        val voice = setup.getValue("generationConfig").jsonObject
            .getValue("speechConfig").jsonObject
            .getValue("voiceConfig").jsonObject
            .getValue("prebuiltVoiceConfig").jsonObject
            .getValue("voiceName").jsonPrimitive.content
        assertEquals("Kore", voice)
        assertTrue(LiveProtocol.instruction(settings).contains("repeat it naturally"))
    }

    @Test
    fun audioRoundTripAndServerEvents() {
        val pcm = byteArrayOf(1, 2, 3, 4)
        val sent = json.parseToJsonElement(LiveProtocol.buildRealtimeAudioJson(pcm)).jsonObject
        val data = sent.getValue("realtimeInput").jsonObject
            .getValue("audio").jsonObject
        assertEquals("audio/pcm;rate=16000", data.getValue("mimeType").jsonPrimitive.content)
        assertEquals(pcm.toList(), Base64.getDecoder().decode(data.getValue("data").jsonPrimitive.content).toList())

        val encoded = Base64.getEncoder().encodeToString(pcm)
        val events = LiveProtocol.parseServerMessage(
            """
            {"serverContent":{"interrupted":true,"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"$encoded"}}]}}}
            """.trimIndent(),
        )
        assertTrue(events.any { it is ServerEvent.Interrupted })
        val audio = events.filterIsInstance<ServerEvent.Audio>().single()
        assertEquals(pcm.toList(), audio.pcm.toList())
        assertTrue(LiveProtocol.parseServerMessage("""{"setupComplete":{}}""").contains(ServerEvent.SetupComplete))
        val away = LiveProtocol.parseServerMessage("""{"goAway":{"timeLeft":"50s"}}""")
            .filterIsInstance<ServerEvent.GoAway>().single()
        assertEquals("50s", away.timeLeft)
        assertTrue(LiveProtocol.parseServerMessage("not-json").isEmpty())
    }

    @Test
    fun redactsKeysAndClassifiesErrors() {
        val secret = "AIzaSyDUMMYKEY1234567890"
        val redacted = LiveProtocol.redact("wss://example?key=$secret")
        assertFalse(redacted.contains(secret))
        assertTrue(redacted.contains("key=***"))
        assertEquals(GeminiProblem.AUTH, GeminiErrors.classify("API key not valid"))
        val message = GeminiErrors.userMessage("permission_denied $secret")
        assertTrue(message.contains("Ключ"))
        assertFalse(message.contains(secret))
        assertEquals(GeminiProblem.TRANSIENT, GeminiErrors.classify("timeout"))
    }

    @Test
    fun catalogCoversRussianAndIsUnique() {
        assertTrue(Languages.all.size >= 70)
        assertEquals(Languages.all.size, Languages.all.map { it.code }.toSet().size)
        assertEquals("Русский", Languages.label("ru"))
        assertEquals("Russian", Languages.find("ru")?.english)
        assertEquals("Авто", Languages.label("auto"))
        Languages.quickCodes.forEach { assertTrue(Languages.find(it) != null) }
    }
}
