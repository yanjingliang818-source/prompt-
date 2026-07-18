package com.workflowai.gemora.core.model

/**
 * An API model identifier is deliberately open rather than an enum. DeepSeek can add
 * models without requiring a client release, while [DeepSeekModels] provides the
 * built-in choices used by the UI.
 */
@JvmInline
value class DeepSeekModel(val id: String) {
    init {
        require(id.isNotBlank()) { "Model id cannot be blank" }
    }

    override fun toString(): String = id
}

object DeepSeekModels {
    val V4_FLASH = DeepSeekModel("deepseek-v4-flash")
    val V4_PRO = DeepSeekModel("deepseek-v4-pro")
    val V3_2_CHAT = DeepSeekModel("deepseek-chat")
    val V3_2_REASONER = DeepSeekModel("deepseek-reasoner")

    val builtIn: List<DeepSeekModel> = listOf(V4_FLASH, V4_PRO, V3_2_CHAT, V3_2_REASONER)
}

sealed interface ModelSelection {
    data object Inherit : ModelSelection
    data class Specific(val model: DeepSeekModel) : ModelSelection
}

enum class ThinkingPreference { INHERIT, ENABLED, DISABLED }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class ReasoningEffort { HIGH, MAX }
enum class MessageRole { USER, ASSISTANT }
enum class MessageStatus { COMPLETE, STREAMING, TRUNCATED, INCOMPLETE, ERROR, STOPPED }

/** Transient generation phase; unlike MessageStatus this is not a terminal result. */
enum class GenerationPhase { THINKING, CONTENT, REPAIRING }

data class Mora(
    val id: String,
    val name: String,
    val description: String = "",
    val systemPrompt: String,
    val welcomeMessage: String = "",
    val starters: List<String> = emptyList(),
    val emoji: String = "💬",
    val color: String = "#8A83DA",
    val category: String = "未分类",
    val tags: List<String> = emptyList(),
    val model: ModelSelection = ModelSelection.Inherit,
    val thinking: ThinkingPreference = ThinkingPreference.INHERIT,
    val favorite: Boolean = false,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
) {
    init {
        require(id.isNotBlank()) { "Mora id cannot be blank" }
        require(name.isNotBlank()) { "Mora name cannot be blank" }
        require(systemPrompt.length <= MAX_PROMPT_LENGTH) {
            "System prompt cannot exceed $MAX_PROMPT_LENGTH characters"
        }
    }

    companion object {
        const val MAX_PROMPT_LENGTH: Int = 50_000
    }
}

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val parentId: String? = null,
    val role: MessageRole,
    val content: String,
    val reasoning: String = "",
    val status: MessageStatus = MessageStatus.COMPLETE,
    val createdAtEpochMillis: Long,
    val model: DeepSeekModel? = null,
    val finishReason: String? = null,
    val error: String? = null,
) {
    init {
        require(id.isNotBlank()) { "Message id cannot be blank" }
        require(conversationId.isNotBlank()) { "Conversation id cannot be blank" }
    }
}

data class MemoryEntry(
    val id: String,
    val content: String,
    val sourceMessageId: String? = null,
    val createdAtEpochMillis: Long,
) {
    init {
        require(id.isNotBlank()) { "Memory id cannot be blank" }
        require(content.isNotBlank()) { "Memory content cannot be blank" }
    }
}

data class Conversation(
    val id: String,
    val moraId: String,
    val title: String,
    /** Parent message id to currently selected child message id. */
    val selectedChildByParent: Map<String, String> = emptyMap(),
    val modelOverride: ModelSelection = ModelSelection.Inherit,
    val memoryEnabled: Boolean = false,
    val memoryDepth: Int = DEFAULT_MEMORY_DEPTH,
    val memories: List<MemoryEntry> = emptyList(),
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
) {
    init {
        require(id.isNotBlank()) { "Conversation id cannot be blank" }
        require(moraId.isNotBlank()) { "Mora id cannot be blank" }
        require(memoryDepth in MIN_MEMORY_DEPTH..MAX_MEMORY_DEPTH) {
            "Memory depth must be between $MIN_MEMORY_DEPTH and $MAX_MEMORY_DEPTH"
        }
    }

    companion object {
        const val MIN_MEMORY_DEPTH = 2
        const val MAX_MEMORY_DEPTH = 30
        const val DEFAULT_MEMORY_DEPTH = 6
    }
}

data class AppSettings(
    val endpoint: String = "https://api.deepseek.com/chat/completions",
    val defaultModel: DeepSeekModel = DeepSeekModels.V3_2_CHAT,
    val thinkingEnabled: Boolean = false,
    val reasoningEffort: ReasoningEffort = ReasoningEffort.HIGH,
    val maxTokens: Int = 8_192,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val defaultMemoryEnabled: Boolean = false,
    val defaultMemoryDepth: Int = Conversation.DEFAULT_MEMORY_DEPTH,
    /** Only the presence flag is persisted here; the secret lives in Android Keystore. */
    val apiKeyConfigured: Boolean = false,
    val onboardingDismissed: Boolean = false,
    val detailsInitiallyExpanded: Boolean = false,
    val reducedMotion: Boolean = false,
) {
    init {
        require(endpoint.startsWith("https://")) { "Endpoint must use HTTPS" }
        require(maxTokens > 0) { "maxTokens must be positive" }
        require(defaultMemoryDepth in Conversation.MIN_MEMORY_DEPTH..Conversation.MAX_MEMORY_DEPTH)
    }
}

// ── Message Branch Models ────────────────────────────────────────────────────

/** One version of a message within a branch group. */
data class MessageVersion(
    val id: String,
    val branchGroupId: String,
    val parentMessageId: String?,
    val sourceMessageId: String?,
    val versionIndex: Int,
    val createdAt: Long,
    val content: String,
)

/** A group of sibling message versions (e.g. edits or regenerations). */
data class BranchGroup(
    val id: String,
    val versionIds: List<String>,
    val activeVersionId: String,
)
