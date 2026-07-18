package com.workflowai.gemora.core.model

data class ApiMessage(
    val role: ApiRole,
    val content: String,
)

enum class ApiRole(val wireName: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant"),
}

data class DeepSeekChatRequest(
    val requestId: String,
    val endpoint: String,
    val model: DeepSeekModel,
    val messages: List<ApiMessage>,
    val thinkingEnabled: Boolean,
    val reasoningEffort: ReasoningEffort,
    val maxTokens: Int,
    val temperature: Double? = null,
    val topP: Double? = null,
    val presencePenalty: Double? = null,
    val frequencyPenalty: Double? = null,
    val stream: Boolean = true,
) {
    init {
        require(requestId.isNotBlank()) { "Request id cannot be blank" }
        require(
            endpoint.startsWith("https://") || endpoint.startsWith("http://localhost") ||
                endpoint.startsWith("http://127.0.0.1"),
        ) { "Endpoint must use HTTPS (except local development endpoints)" }
        require(messages.isNotEmpty()) { "At least one message is required" }
        require(maxTokens > 0) { "maxTokens must be positive" }
        require(temperature == null || temperature in 0.0..2.0) {
            "temperature must be between 0 and 2"
        }
        require(topP == null || topP in 0.0..1.0) { "topP must be between 0 and 1" }
        require(presencePenalty == null || presencePenalty in -2.0..2.0) {
            "presencePenalty must be between -2 and 2"
        }
        require(frequencyPenalty == null || frequencyPenalty in -2.0..2.0) {
            "frequencyPenalty must be between -2 and 2"
        }
    }
}

/** One normalized event emitted by the DeepSeek SSE transport. */
data class DeepSeekStreamDelta(
    val requestId: String,
    val content: String = "",
    val reasoning: String = "",
    val finishReason: String? = null,
    val model: DeepSeekModel? = null,
    val done: Boolean = false,
    val error: StreamError? = null,
    val usage: TokenUsage? = null,
)

data class StreamError(
    val code: String? = null,
    val message: String,
    val retryable: Boolean = false,
)

data class TokenUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = promptTokens + completionTokens,
)
