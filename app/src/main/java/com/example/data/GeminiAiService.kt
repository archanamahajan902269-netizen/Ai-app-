package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AiLanguage
import com.example.model.AiMode
import com.example.model.AttachmentPayload
import com.example.model.ChatMessage
import com.example.model.GameCharacterSpec
import com.example.model.GameDesignSpec
import com.example.model.GameMissionSpec
import com.example.model.MessageRole
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"

private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class ImageAspectOption(val label: String, val ratio: AspectRatio) {
    SQUARE("1:1", AspectRatio.SQUARE_1x1),
    LANDSCAPE("16:9", AspectRatio.LANDSCAPE_16x9),
    PORTRAIT("9:16", AspectRatio.PORTRAIT_9x16),
    CLASSIC("4:3", AspectRatio.LANDSCAPE_4x3)
}

class GeminiAiService {

    private fun languageInstruction(language: AiLanguage): String = when (language) {
        AiLanguage.AUTO ->
            "Respond in the same language the user writes or speaks in (fluently supporting English, Hindi in Devanagari, and Marathi in Devanagari)."
        AiLanguage.ENGLISH ->
            "Always respond in clear, natural English."
        AiLanguage.HINDI ->
            "Always respond in natural, fluent Hindi (Devanagari script). Keep code snippets, math symbols, and technical identifiers accurate."
        AiLanguage.MARATHI ->
            "Always respond in natural, fluent Marathi (Devanagari script). Keep code snippets, math symbols, and technical identifiers accurate."
    }

    private fun buildSystemInstruction(
        mode: AiMode,
        language: AiLanguage,
        isVoiceMode: Boolean
    ): Content = content {
        val voiceExtra = if (isVoiceMode) {
            " The user is in live voice conversation mode, so keep answers conversational, warm, natural for spoken playback, and concise (2 to 5 crisp sentences without markdown code fences or heavy symbols)."
        } else {
            ""
        }
        text("${mode.systemPrompt} ${languageInstruction(language)}$voiceExtra")
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        mode: AiMode,
        language: AiLanguage,
        isVoiceMode: Boolean
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = buildSystemInstruction(mode, language, isVoiceMode)
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamChatReply(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        mode: AiMode,
        language: AiLanguage,
        attachment: AttachmentPayload? = null,
        isVoiceMode: Boolean = false,
        onChunk: (accumulatedText: String) -> Unit
    ): String {
        val primary = createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, mode, language, isVoiceMode)
        val fallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, mode, language, isVoiceMode)

        // Build clean history (last 20 turns, skipping empty text entries)
        val history: List<Content> = historyMessages
            .takeLast(20)
            .filter { it.text.isNotBlank() }
            .map { msg ->
                val role = if (msg.resolvedRole == MessageRole.USER) "user" else "model"
                content(role) { text(msg.text) }
            }

        val currentTurn = content("user") {
            attachment?.bitmap?.let { image(it) }
            attachment?.pdfBytes?.let { bytes ->
                inlineData(bytes, "application/pdf")
            }
            val textBlock = buildString {
                if (!attachment?.textContent.isNullOrBlank()) {
                    append("Attached document (${attachment?.name}):\n")
                    append(attachment?.textContent?.take(12000))
                    append("\n\n")
                } else if (attachment != null && attachment.bitmap == null && attachment.pdfBytes == null) {
                    append("Attached file: ${attachment.name}\n\n")
                }
                append(userPrompt)
            }
            text(textBlock)
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(currentTurn).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }

    private val gameDesignSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string(description = "Catchy title of the game"),
                "genre" to Schema.string(description = "Primary genre (e.g. Action RPG, Co-op Survival)"),
                "pitch" to Schema.string(description = "Two-sentence high-concept elevator pitch"),
                "coreLoop" to Schema.string(description = "The repeatable core gameplay loop"),
                "worldSetting" to Schema.string(description = "Rich 3D world, biomes, lighting, and atmosphere"),
                "visualStyle" to Schema.string(description = "Art direction and rendering style"),
                "recommendedEngine" to Schema.string(description = "Best engine (Unreal 5, Unity, Godot 4) and brief why"),
                "characters" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string(),
                            "role" to Schema.string(),
                            "trait" to Schema.string()
                        )
                    ),
                    description = "3 memorable main characters"
                ),
                "missions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(),
                            "objective" to Schema.string(),
                            "biome" to Schema.string()
                        )
                    ),
                    description = "3 starter levels or missions"
                ),
                "nextSteps" to Schema.array(
                    items = Schema.string(),
                    description = "3 practical first steps to prototype the game"
                )
            )
        )
    }

    private fun createGameSpecModel(
        modelName: String,
        level: ThinkingLevel,
        language: AiLanguage
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = gameDesignSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content {
            text("You are ADIYAM Gaming Architect. Design original, exciting, playable games. ${languageInstruction(language)}")
        }
    )

    suspend fun generateGameBlueprint(
        conceptPrompt: String,
        genreHint: String,
        language: AiLanguage
    ): GameDesignSpec {
        val primary = createGameSpecModel(PRIMARY_MODEL, ThinkingLevel.LOW, language)
        val fallback = createGameSpecModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, language)
        val fullPrompt = "Design a complete game blueprint for this idea: '$conceptPrompt'. Genre preference: $genreHint."

        val rawJson = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        check(rawJson.isNotBlank()) { "Model returned empty blueprint JSON." }

        val json = JSONObject(rawJson)
        val charsJson = json.optJSONArray("characters")
        val characters = buildList {
            if (charsJson != null) {
                for (i in 0 until charsJson.length()) {
                    val obj = charsJson.optJSONObject(i) ?: continue
                    add(
                        GameCharacterSpec(
                            name = obj.optString("name", "Hero"),
                            role = obj.optString("role", "Protagonist"),
                            trait = obj.optString("trait", "Brave")
                        )
                    )
                }
            }
        }
        val missionsJson = json.optJSONArray("missions")
        val missions = buildList {
            if (missionsJson != null) {
                for (i in 0 until missionsJson.length()) {
                    val obj = missionsJson.optJSONObject(i) ?: continue
                    add(
                        GameMissionSpec(
                            title = obj.optString("title", "Chapter 1"),
                            objective = obj.optString("objective", "Explore the world"),
                            biome = obj.optString("biome", "Starting Realm")
                        )
                    )
                }
            }
        }
        val nextStepsJson = json.optJSONArray("nextSteps")
        val nextSteps = buildList {
            if (nextStepsJson != null) {
                for (i in 0 until nextStepsJson.length()) {
                    val item = nextStepsJson.optString(i)
                    if (item.isNotBlank()) add(item)
                }
            }
        }

        return GameDesignSpec(
            title = json.optString("title", "Untitled Game"),
            genre = json.optString("genre", genreHint),
            pitch = json.optString("pitch", ""),
            coreLoop = json.optString("coreLoop", ""),
            worldSetting = json.optString("worldSetting", ""),
            visualStyle = json.optString("visualStyle", ""),
            recommendedEngine = json.optString("recommendedEngine", ""),
            characters = characters,
            missions = missions,
            nextSteps = nextSteps
        )
    }

    suspend fun generateImage(
        prompt: String,
        aspectOption: ImageAspectOption = ImageAspectOption.SQUARE,
        referenceBitmap: Bitmap? = null
    ): Bitmap {
        val model = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(aspectOption.ratio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (referenceBitmap != null) {
                model.generateContent(
                    content {
                        image(referenceBitmap)
                        text(prompt)
                    }
                )
            } else {
                model.generateContent(prompt)
            }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("No image was returned by the model.")
        }
    }
}
