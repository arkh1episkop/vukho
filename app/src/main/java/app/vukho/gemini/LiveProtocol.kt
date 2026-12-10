package app.vukho.gemini

import app.vukho.settings.TranslateSettings
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Gemini 4 Live Translate is the current dedicated speech-to-speech model on the
 * Live API (stable, December 2026). It is a continuous interpreter, not a dialog
 * model: audio in at 16 kHz, translated audio out at 24 kHz, no tools or text input.
 * It starts roughly twice as fast as gemini-3.5-live-translate-preview.
 */
object GeminiModels {
    const val ID = "gemini-4-live-translate"
    const val RESOURCE = "models/gemini-4-live-translate"
    const val WS_URL =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    const val INPUT_RATE = 16_000
    const val OUTPUT_RATE = 24_000
    const val CHUNK_MS = 100
}

sealed interface ServerEvent {
    data object SetupComplete : ServerEvent
    data class Audio(val pcm: ByteArray) : ServerEvent
    data object Interrupted : ServerEvent
    data class GoAway(val timeLeft: String?) : ServerEvent
}

object LiveProtocol {
    private val json = Json { ignoreUnknownKeys = true }
    private val keyParam = Regex("(?i)(key=)[^&\\s]+")
    private val studioKey = Regex("AIza[0-9A-Za-z_\\-]{10,}")

    fun websocketUrl(apiKey: String): String {
        val encoded = java.net.URLEncoder.encode(apiKey, Charsets.UTF_8.name())
        return "${GeminiModels.WS_URL}?key=$encoded"
    }

    fun redact(raw: String): String = raw.replace(keyParam, "$1***").replace(studioKey, "AIza***")

    fun instruction(settings: TranslateSettings): String {
        val safe = settings.sanitized()
        val language = Languages.find(safe.targetLanguage)
        val name = language?.english ?: safe.targetLanguage
        val echo = if (safe.echoTargetLanguage) {
            "If the speech is already in $name, repeat it naturally in $name."
        } else {
            "If the speech is already in $name, stay silent."
        }
        return """
            You are a simultaneous interpreter. Translate every spoken utterance faithfully into $name (${safe.targetLanguage}).
            Preserve meaning, names, numbers, and the speaker's register.
            If someone asks a question, translate the question. Do not answer it.
            Do not add greetings, commentary, or explanations.
            If the audio is silence, music, noise, or not speech, stay silent and produce no words.
            $echo
        """.trimIndent()
    }

    fun buildSetupJson(settings: TranslateSettings): String {
        val safe = settings.sanitized()
        val generation = buildJsonObject {
            put("responseModalities", buildJsonArray { add(JsonPrimitive("AUDIO")) })
            put(
                "translationConfig",
                buildJsonObject {
                    put("targetLanguageCode", safe.targetLanguage)
                    put("echoTargetLanguage", safe.echoTargetLanguage)
                },
            )
            if (safe.voiceName.isNotBlank()) {
                put(
                    "speechConfig",
                    buildJsonObject {
                        put(
                            "voiceConfig",
                            buildJsonObject {
                                put(
                                    "prebuiltVoiceConfig",
                                    buildJsonObject { put("voiceName", safe.voiceName) },
                                )
                            },
                        )
                    },
                )
            }
        }
        val setup = buildJsonObject {
            put("model", GeminiModels.RESOURCE)
            put(
                "systemInstruction",
                buildJsonObject {
                    put(
                        "parts",
                        buildJsonArray {
                            add(buildJsonObject { put("text", instruction(safe)) })
                        },
                    )
                },
            )
            if (safe.sourceLanguage != "auto") {
                put(
                    "inputAudioTranscription",
                    buildJsonObject {
                        put("languageCodes", buildJsonArray { add(JsonPrimitive(safe.sourceLanguage)) })
                    },
                )
            }
            put("generationConfig", generation)
        }
        return buildJsonObject { put("setup", setup) }.toString()
    }

    fun buildRealtimeAudioJson(pcm: ByteArray): String {
        val encoded = Base64.getEncoder().encodeToString(pcm)
        return buildJsonObject {
            put(
                "realtimeInput",
                buildJsonObject {
                    put(
                        "audio",
                        buildJsonObject {
                            put("mimeType", "audio/pcm;rate=${GeminiModels.INPUT_RATE}")
                            put("data", encoded)
                        },
                    )
                },
            )
        }.toString()
    }

    fun buildAudioStreamEndJson(): String = buildJsonObject {
        put("realtimeInput", buildJsonObject { put("audioStreamEnd", true) })
    }.toString()

    fun parseServerMessage(text: String): List<ServerEvent> = try {
        parseServerMessageUnsafe(text)
    } catch (_: Exception) {
        emptyList()
    }

    private fun parseServerMessageUnsafe(text: String): List<ServerEvent> {
        val root = json.parseToJsonElement(text) as? JsonObject ?: return emptyList()
        val events = ArrayList<ServerEvent>(2)
        if ("setupComplete" in root) events += ServerEvent.SetupComplete
        root["goAway"]?.let { go ->
            val time = when (go) {
                is JsonObject -> go["timeLeft"]?.let { elementText(it) }
                else -> elementText(go)
            }
            events += ServerEvent.GoAway(time)
        }
        val server = root["serverContent"] as? JsonObject
        if (server != null) {
            val interrupted = (server["interrupted"] as? JsonPrimitive)?.contentOrNull
            if (interrupted == "true") events += ServerEvent.Interrupted
            val parts = server["modelTurn"]?.let { it as? JsonObject }?.get("parts")
            if (parts != null) {
                for (part in parts.jsonArray) {
                    val obj = part as? JsonObject ?: continue
                    val inline = (obj["inlineData"] as? JsonObject) ?: (obj["inline_data"] as? JsonObject)
                    val data = inline?.get("data")?.let { (it as? JsonPrimitive)?.contentOrNull }
                    if (!data.isNullOrBlank()) {
                        val pcm = try {
                            Base64.getMimeDecoder().decode(data)
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                        if (pcm != null && pcm.isNotEmpty()) events += ServerEvent.Audio(pcm)
                    }
                }
            }
        }
        return events
    }

    private fun elementText(element: kotlinx.serialization.json.JsonElement): String? = when (element) {
        is JsonPrimitive -> element.contentOrNull
        is JsonObject -> element.toString()
        else -> null
    }
}

enum class GeminiProblem { AUTH, CONFIG, TRANSIENT }

object GeminiErrors {
    fun classify(raw: String): GeminiProblem {
        val text = raw.lowercase()
        if (
            listOf("api key", "api_key", "unauthenticated", "permission_denied", "invalid api").any { it in text }
        ) {
            return GeminiProblem.AUTH
        }
        if (
            listOf("invalid_argument", "voice", "targetlanguage", "model not found", "not_found").any { it in text }
        ) {
            return GeminiProblem.CONFIG
        }
        return GeminiProblem.TRANSIENT
    }

    fun userMessage(raw: String): String {
        val safe = LiveProtocol.redact(raw).replace('\n', ' ').take(160)
        return when (classify(raw)) {
            GeminiProblem.AUTH -> "Ключ API отклонён. Проверьте его в Google AI Studio."
            GeminiProblem.CONFIG -> "Сессия отклонена. Проверьте язык и голос. $safe"
            GeminiProblem.TRANSIENT -> "Связь с Gemini прервалась. Переподключаюсь."
        }
    }
}
