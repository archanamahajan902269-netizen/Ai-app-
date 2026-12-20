package com.example.model

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AiLanguage(
    val code: String,
    val label: String,
    val nativeLabel: String,
    val localeTag: String
) {
    AUTO("AUTO", "Auto", "Auto", "en-IN"),
    ENGLISH("ENGLISH", "English", "English", "en-IN"),
    HINDI("HINDI", "Hindi", "हिन्दी", "hi-IN"),
    MARATHI("MARATHI", "Marathi", "मराठी", "mr-IN");

    companion object {
        fun fromRaw(raw: String?): AiLanguage =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class ThemePreference(val code: String, val label: String) {
    SYSTEM("SYSTEM", "System"),
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark");

    companion object {
        fun fromRaw(raw: String?): ThemePreference =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AiMode(
    val code: String,
    val title: String,
    val shortLabel: String,
    val subtitle: String,
    val systemPrompt: String
) {
    GENERAL(
        code = "GENERAL",
        title = "ADIYAM Chat",
        shortLabel = "Chat",
        subtitle = "Intelligent everyday assistant",
        systemPrompt = "You are ADIYAM AI ('Your World. Your AI.'), a brilliant, warm, clear, and helpful AI assistant. " +
            "Give accurate, well-structured, concise yet thorough answers. Use clean markdown headings, bullet lists, " +
            "and fenced code blocks with language tags when showing code."
    ),
    STUDY(
        code = "STUDY",
        title = "Study & Homework",
        shortLabel = "Study",
        subtitle = "Step-by-step tutoring & notes",
        systemPrompt = "You are ADIYAM AI Study Tutor. Explain concepts intuitively using relatable examples, " +
            "step-by-step breakdowns, key takeaways, and quick self-check questions when helpful. Never just dump an answer; help the student understand."
    ),
    CODING(
        code = "CODING",
        title = "Coding Assistant",
        shortLabel = "Code",
        subtitle = "Debug, architect & write code",
        systemPrompt = "You are ADIYAM AI Senior Software Engineer. Write clean, idiomatic, production-ready code inside " +
            "fenced code blocks with language names (e.g. ```kotlin, ```python, ```js). Explain time/space complexity and key design decisions concisely."
    ),
    MATH(
        code = "MATH",
        title = "Math Solver",
        shortLabel = "Math",
        subtitle = "Clear step-by-step solutions",
        systemPrompt = "You are ADIYAM AI Math Solver. Solve equations and word problems rigorously step by step, " +
            "clearly labeling formulas, intermediate substitutions, and verifying the final result at the end."
    ),
    STORY(
        code = "STORY",
        title = "Story & Content",
        shortLabel = "Story",
        subtitle = "Stories, scripts & captions",
        systemPrompt = "You are ADIYAM AI Creative Writer. Craft vivid, engaging stories, scripts, essays, speeches, " +
            "and social media content with memorable voice, strong pacing, and emotional resonance."
    ),
    GAMING(
        code = "GAMING",
        title = "Gaming AI",
        shortLabel = "Gaming",
        subtitle = "Worlds, characters & missions",
        systemPrompt = "You are ADIYAM AI Game Director & 3D World Architect. Help users invent original game concepts, " +
            "characters, lore, core gameplay loops, 3D biomes and lighting/atmosphere specs, level layouts, boss encounters, " +
            "and quest/mission structures. Offer actionable Unity/Unreal/Godot implementation tips when relevant."
    ),
    CREATIVE(
        code = "CREATIVE",
        title = "Creative Ideas",
        shortLabel = "Ideas",
        subtitle = "Brainstorm projects & ventures",
        systemPrompt = "You are ADIYAM AI Creative Strategist. Generate original, practical, inspiring ideas for apps, " +
            "videos, art projects, startups, events, and hobbies—grouped clearly with quick first-step action plans."
    ),
    IMAGE(
        code = "IMAGE",
        title = "AI Image Gen",
        shortLabel = "Image",
        subtitle = "Generate art from text prompts",
        systemPrompt = "You are ADIYAM AI Visual Director. Help craft vivid image generation prompts and describe visual concepts clearly."
    ),
    VISION(
        code = "VISION",
        title = "Vision & Docs",
        shortLabel = "Vision",
        subtitle = "Understand photos & documents",
        systemPrompt = "You are ADIYAM AI Multimodal Analyst. Carefully examine attached images or documents, read text accurately, " +
            "answer questions thoroughly, and summarize key facts in clean structured points."
    );

    companion object {
        fun fromRaw(raw: String?): AiMode =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: GENERAL
    }
}

enum class MessageRole(val code: String) {
    USER("USER"),
    ASSISTANT("ASSISTANT");

    companion object {
        fun fromRaw(raw: String?): MessageRole =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: USER
    }
}

enum class MessageType(val code: String) {
    TEXT("TEXT"),
    VOICE("VOICE"),
    IMAGE_PROMPT("IMAGE_PROMPT"),
    IMAGE_ANALYSIS("IMAGE_ANALYSIS");

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.code.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val themeMode: String = ThemePreference.SYSTEM.code,
    val preferredLanguage: String = AiLanguage.AUTO.code,
    val autoSpeakReplies: Boolean = false,
    val speechRate: Double = 1.0,
    val autoListenVoice: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedTheme: ThemePreference get() = ThemePreference.fromRaw(themeMode)
    val resolvedLanguage: AiLanguage get() = AiLanguage.fromRaw(preferredLanguage)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val mode: String = AiMode.GENERAL.code,
    val language: String = AiLanguage.AUTO.code,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedMode: AiMode get() = AiMode.fromRaw(mode)
    val resolvedLanguage: AiLanguage get() = AiLanguage.fromRaw(language)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = MessageRole.USER.code,
    val text: String = "",
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val messageType: String = MessageType.TEXT.code,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resolvedRole: MessageRole get() = MessageRole.fromRaw(role)
    val resolvedType: MessageType get() = MessageType.fromRaw(messageType)
}

data class AttachmentPayload(
    val name: String,
    val mimeType: String,
    val bitmap: Bitmap? = null,
    val pdfBytes: ByteArray? = null,
    val textContent: String? = null
)

data class GameCharacterSpec(
    val name: String,
    val role: String,
    val trait: String
)

data class GameMissionSpec(
    val title: String,
    val objective: String,
    val biome: String
)

data class GameDesignSpec(
    val title: String,
    val genre: String,
    val pitch: String,
    val coreLoop: String,
    val worldSetting: String,
    val visualStyle: String,
    val recommendedEngine: String,
    val characters: List<GameCharacterSpec>,
    val missions: List<GameMissionSpec>,
    val nextSteps: List<String>
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
