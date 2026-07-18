package com.workflowai.gemora.core.network

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import android.util.Log
import com.workflowai.gemora.core.model.DeepSeekChatRequest
import com.workflowai.gemora.core.model.DeepSeekModel
import com.workflowai.gemora.core.model.DeepSeekStreamDelta
import com.workflowai.gemora.core.model.StreamError
import com.workflowai.gemora.core.model.TokenUsage
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class DeepSeekClient(
    private val httpClient: OkHttpClient = OkHttpClient(),
) : DeepSeekApi {
    private val activeCalls = ConcurrentHashMap<String, Call>()

    override fun streamChat(request: DeepSeekChatRequest, apiKey: String): Flow<DeepSeekStreamDelta> =
        callbackFlow {
            require(apiKey.isNotBlank()) { "API key cannot be blank" }
            val call = httpClient.newCall(buildChatRequest(request, apiKey))
            activeCalls.put(request.requestId, call)?.cancel()

            val reader = launch(Dispatchers.IO) {
                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            trySend(errorDelta(request.requestId, mapHttpFailure(response)))
                            return@use
                        }
                        val source = response.body?.source()
                        if (source == null) {
                            trySend(
                                errorDelta(
                                    request.requestId,
                                    DeepSeekFailure.MalformedResponse("DeepSeek returned an empty response"),
                                ),
                            )
                            return@use
                        }
                        var terminalSent = false
                        val pendingDataLines = mutableListOf<String>()

                        fun dispatchEvent(data: String): Boolean {
                            if (data.isBlank()) return false
                            if (data.trim() == DONE_MARKER) {
                                if (!terminalSent) {
                                    trySend(DeepSeekStreamDelta(requestId = request.requestId, done = true))
                                }
                                terminalSent = true
                                return true
                            }
                            return try {
                                if (BuildConfig.DEBUG) runCatching { Log.d(RAW_SSE_LOG_TAG, data) }
                                val delta = parseDelta(request.requestId, data)
                                trySend(delta)
                                terminalSent = terminalSent || delta.done
                                delta.done
                            } catch (error: Exception) {
                                // A relay may emit one non-standard event between valid
                                // OpenAI events. Never abort and discard already received
                                // content; preserve the raw event as visible fallback.
                                if (BuildConfig.DEBUG) runCatching {
                                    Log.w(RAW_SSE_LOG_TAG, "Unrecognized event preserved as content", error)
                                }
                                trySend(
                                    DeepSeekStreamDelta(
                                        requestId = request.requestId,
                                        content = data,
                                    ),
                                )
                                false
                            }
                        }

                        while (!source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            if (line.isBlank()) {
                                val data = pendingDataLines.joinToString("\n").trim()
                                pendingDataLines.clear()
                                if (dispatchEvent(data)) break
                                continue
                            }
                            if (line.startsWith(":")) continue // SSE heartbeat/comment.
                            if (line.startsWith(DATA_PREFIX, ignoreCase = true)) {
                                pendingDataLines += line.substringAfter(':').trimStart()
                            }
                        }
                        if (!terminalSent && pendingDataLines.isNotEmpty()) {
                            dispatchEvent(pendingDataLines.joinToString("\n").trim())
                        }
                        if (!terminalSent) {
                            trySend(DeepSeekStreamDelta(requestId = request.requestId, done = true))
                        }
                    }
                } catch (_: CancellationException) {
                    // Cancellation is expected and must not be surfaced as a network failure.
                } catch (error: IOException) {
                    if (!call.isCanceled()) {
                        trySend(
                            errorDelta(
                                request.requestId,
                                DeepSeekFailure.Network(error.message ?: "Network request failed"),
                            ),
                        )
                    }
                } finally {
                    activeCalls.remove(request.requestId, call)
                    channel.close()
                }
            }

            awaitClose {
                call.cancel()
                reader.cancel()
                activeCalls.remove(request.requestId, call)
            }
        }

    override suspend fun listModels(endpoint: String, apiKey: String): List<DeepSeekModel> {
        require(apiKey.isNotBlank()) { "API key cannot be blank" }
        val request = Request.Builder()
            .url(modelsUrl(endpoint))
            .header(AUTHORIZATION, "Bearer ${apiKey.trim()}")
            .header(ACCEPT, JSON_MEDIA_TYPE)
            .get()
            .build()
        val call = httpClient.newCall(request)
        val body = suspendCancellableCoroutine<String> { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, error: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(
                            DeepSeekException(DeepSeekFailure.Network(error.message ?: "Network request failed")),
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if (!continuation.isActive) return
                        if (!response.isSuccessful) {
                            continuation.resumeWithException(DeepSeekException(mapHttpFailure(response)))
                            return
                        }
                        continuation.resume(response.body?.string().orEmpty())
                    }
                }
            })
        }
        return try {
            val root = JsonParser.parseString(body).asJsonObject
            root.arrayOrNull("data")
                ?.mapNotNull { item ->
                    item.takeIf { it.isJsonObject }?.asJsonObject?.stringOrEmpty("id")
                        ?.takeIf(String::isNotBlank)?.let(::DeepSeekModel)
                }
                .orEmpty()
        } catch (error: Exception) {
            throw DeepSeekException(
                DeepSeekFailure.MalformedResponse(error.message ?: "Unable to parse model list"),
            )
        }
    }

    override fun cancel(requestId: String) {
        activeCalls.remove(requestId)?.cancel()
    }

    override fun cancelAll() {
        activeCalls.values.forEach(Call::cancel)
        activeCalls.clear()
    }

    private fun buildChatRequest(request: DeepSeekChatRequest, apiKey: String): Request {
        val payload = JsonObject().apply {
            addProperty("model", request.model.id)
            add("messages", com.google.gson.JsonArray().also { messages ->
                request.messages.forEach { message ->
                    messages.add(JsonObject().apply {
                        addProperty("role", message.role.wireName)
                        addProperty("content", message.content)
                    })
                }
            })
            addProperty("stream", true)
            addProperty("max_tokens", request.maxTokens)
            request.temperature?.let { addProperty("temperature", it) }
            request.topP?.let { addProperty("top_p", it) }
            request.presencePenalty?.let { addProperty("presence_penalty", it) }
            request.frequencyPenalty?.let { addProperty("frequency_penalty", it) }
            add("thinking", JsonObject().apply {
                addProperty("type", if (request.thinkingEnabled) "enabled" else "disabled")
            })
            addProperty("reasoning_effort", request.reasoningEffort.name.lowercase(Locale.ROOT))
            add("stream_options", JsonObject().apply { addProperty("include_usage", true) })
        }
        return Request.Builder()
            .url(chatUrl(request.endpoint))
            .header(AUTHORIZATION, "Bearer ${apiKey.trim()}")
            .header(ACCEPT, EVENT_STREAM_MEDIA_TYPE)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE.toMediaType()))
            .build()
    }

    private fun parseDelta(requestId: String, data: String): DeepSeekStreamDelta {
        val root = JsonParser.parseString(data).asJsonObject
        root.objectOrNull("error")?.let { error ->
            return DeepSeekStreamDelta(
                requestId = requestId,
                done = true,
                error = StreamError(
                    code = error.stringOrNull("code"),
                    message = error.stringOrNull("message") ?: "DeepSeek returned an error",
                    retryable = false,
                ),
            )
        }
        val choice = root.arrayOrNull("choices")?.firstOrNull()
            ?.takeIf { it.isJsonObject }?.asJsonObject
        val delta = choice?.objectOrNull("delta") ?: choice?.objectOrNull("message")
        val finishReason = choice?.stringOrNull("finish_reason")
        val usage = root.objectOrNull("usage")?.let {
            TokenUsage(
                promptTokens = it.intOrZero("prompt_tokens"),
                completionTokens = it.intOrZero("completion_tokens"),
                totalTokens = it.intOrZero("total_tokens"),
            )
        }
        val model = root.stringOrNull("model")
            ?.takeIf(String::isNotBlank)?.let(::DeepSeekModel)
        // Providers compatible with the DeepSeek protocol use several names for the
        // private thinking channel. Normalize all of them as reasoning; never fall back
        // to `content`, which is the only user-visible channel.
        val reasoning = delta?.firstNonEmptyText(
            "reasoning_content",
            "reasoning",
            "analysis",
            "thinking_content",
            "thinking",
        ).orEmpty()
        val content = delta?.textOrEmpty("content").orEmpty()
            .ifBlank { choice?.textOrEmpty("text").orEmpty() }
            .ifBlank { root.textOrEmpty("output_text") }
            .ifBlank { root.textOrEmpty("content") }
        return DeepSeekStreamDelta(
            requestId = requestId,
            content = content,
            reasoning = reasoning,
            finishReason = finishReason,
            model = model,
            done = finishReason != null,
            usage = usage,
        )
    }

    private fun mapHttpFailure(response: Response): DeepSeekFailure {
        val body = response.body?.string().orEmpty()
        val parsed = runCatching {
            JsonParser.parseString(body).asJsonObject.objectOrNull("error")
        }.getOrNull()
        val message = parsed?.stringOrNull("message")
            ?: "DeepSeek request failed with HTTP ${response.code}"
        val code = parsed?.stringOrNull("code")
        return when (response.code) {
            401, 403 -> DeepSeekFailure.Unauthorized(message, code)
            429 -> DeepSeekFailure.RateLimited(message, code)
            in 400..499 -> DeepSeekFailure.InvalidRequest(message, code)
            else -> DeepSeekFailure.Server(message, code)
        }
    }

    private fun errorDelta(requestId: String, failure: DeepSeekFailure) = DeepSeekStreamDelta(
        requestId = requestId,
        done = true,
        error = StreamError(failure.code, failure.message, failure.retryable),
    )

    companion object {
        private const val AUTHORIZATION = "Authorization"
        private const val ACCEPT = "Accept"
        private const val JSON_MEDIA_TYPE = "application/json"
        private const val EVENT_STREAM_MEDIA_TYPE = "text/event-stream"
        private const val DATA_PREFIX = "data:"
        private const val DONE_MARKER = "[DONE]"
        private const val RAW_SSE_LOG_TAG = "GemoraSseRaw"

        internal fun chatUrl(endpoint: String): String {
            val value = endpoint.trim().trimEnd('/')
            require(value.startsWith("https://") || value.startsWith("http://localhost") || value.startsWith("http://127.0.0.1")) {
                "Endpoint must use HTTPS"
            }
            return when {
                value.endsWith("/chat/completions") -> value
                value.endsWith("/v1") -> "$value/chat/completions"
                else -> "$value/v1/chat/completions"
            }
        }

        internal fun modelsUrl(endpoint: String): String {
            val chat = chatUrl(endpoint)
            return chat.removeSuffix("/chat/completions") + "/models"
        }
    }
}

private fun JsonObject.objectOrNull(name: String): JsonObject? =
    get(name)?.takeIf { it.isJsonObject }?.asJsonObject

private fun JsonObject.arrayOrNull(name: String): com.google.gson.JsonArray? =
    get(name)?.takeIf { it.isJsonArray }?.asJsonArray

private fun JsonObject.stringOrNull(name: String): String? =
    get(name)?.takeIf { it.isJsonPrimitive }?.asString

private fun JsonObject.stringOrEmpty(name: String): String = stringOrNull(name).orEmpty()

private fun JsonObject.textOrEmpty(name: String): String {
    val value = get(name) ?: return ""
    if (value.isJsonNull) return ""
    if (value.isJsonPrimitive) return value.asString
    if (value.isJsonArray) {
        return value.asJsonArray.joinToString("") { part ->
            when {
                part.isJsonPrimitive -> part.asString
                part.isJsonObject -> part.asJsonObject.stringOrNull("text")
                    ?: part.asJsonObject.stringOrNull("content").orEmpty()
                else -> ""
            }
        }
    }
    if (value.isJsonObject) {
        val objectValue = value.asJsonObject
        return objectValue.textOrEmpty("text")
            .ifBlank { objectValue.textOrEmpty("content") }
            .ifBlank { objectValue.textOrEmpty("value") }
    }
    return ""
}

private fun JsonObject.firstNonEmptyText(vararg names: String): String =
    names.firstNotNullOfOrNull { name -> textOrEmpty(name).takeIf(String::isNotEmpty) }.orEmpty()

private fun JsonObject.intOrZero(name: String): Int =
    runCatching { get(name)?.takeIf { it.isJsonPrimitive }?.asInt ?: 0 }.getOrDefault(0)
