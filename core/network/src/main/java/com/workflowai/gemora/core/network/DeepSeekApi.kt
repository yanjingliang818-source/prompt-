package com.workflowai.gemora.core.network

import com.workflowai.gemora.core.model.DeepSeekChatRequest
import com.workflowai.gemora.core.model.DeepSeekModel
import com.workflowai.gemora.core.model.DeepSeekStreamDelta
import kotlinx.coroutines.flow.Flow

interface DeepSeekApi {
    fun streamChat(request: DeepSeekChatRequest, apiKey: String): Flow<DeepSeekStreamDelta>
    suspend fun listModels(endpoint: String, apiKey: String): List<DeepSeekModel>
    fun cancel(requestId: String)
    fun cancelAll()
}

sealed interface DeepSeekFailure {
    val message: String
    val code: String?
    val retryable: Boolean

    data class Unauthorized(override val message: String, override val code: String? = null) : DeepSeekFailure {
        override val retryable: Boolean = false
    }

    data class RateLimited(override val message: String, override val code: String? = null) : DeepSeekFailure {
        override val retryable: Boolean = true
    }

    data class InvalidRequest(override val message: String, override val code: String? = null) : DeepSeekFailure {
        override val retryable: Boolean = false
    }

    data class Server(override val message: String, override val code: String? = null) : DeepSeekFailure {
        override val retryable: Boolean = true
    }

    data class Network(override val message: String, override val code: String? = null) : DeepSeekFailure {
        override val retryable: Boolean = true
    }

    data class MalformedResponse(override val message: String, override val code: String? = null) : DeepSeekFailure {
        override val retryable: Boolean = false
    }
}

class DeepSeekException(val failure: DeepSeekFailure) : Exception(failure.message)
