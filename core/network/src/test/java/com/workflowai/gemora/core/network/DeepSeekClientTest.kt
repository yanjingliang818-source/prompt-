package com.workflowai.gemora.core.network

import com.google.gson.JsonParser
import com.workflowai.gemora.core.model.ApiMessage
import com.workflowai.gemora.core.model.ApiRole
import com.workflowai.gemora.core.model.DeepSeekChatRequest
import com.workflowai.gemora.core.model.DeepSeekModel
import com.workflowai.gemora.core.model.DeepSeekStreamDelta
import com.workflowai.gemora.core.model.ReasoningEffort
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekClientTest {
    @Test
    fun normalizesSupportedEndpointForms() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            DeepSeekClient.chatUrl("https://api.deepseek.com"),
        )
        assertEquals(
            "https://example.com/v1/chat/completions",
            DeepSeekClient.chatUrl("https://example.com/v1"),
        )
        assertEquals(
            "https://example.com/chat/completions",
            DeepSeekClient.chatUrl("https://example.com/chat/completions"),
        )
    }

    @Test
    fun combinesMultilineDataAndAcceptsNullUsage() = runTest {
        val values = stream(
            """: heartbeat

data: {"model":"deepseek-reasoner",
data: "usage":null,"choices":[{"delta":{"reasoning_content":"思考"},"finish_reason":null}]}

data: {"model":"deepseek-reasoner","usage":null,"choices":[{"delta":{"content":"你好"},"finish_reason":null}]}

data: [DONE]

""",
        )

        assertEquals("思考", values.joinToString("") { it.reasoning })
        assertEquals("你好", values.joinToString("") { it.content })
        assertTrue(values.none { it.error != null })
        assertTrue(values.filterNot { it.done }.all { it.usage == null })
        assertEquals(1, values.count { it.done })
    }

    @Test
    fun acceptsUsageOnlyEventWithEmptyChoices() = runTest {
        val values = stream(
            """data: {"model":"deepseek-chat","choices":[],"usage":{"prompt_tokens":7,"completion_tokens":3,"total_tokens":10}}

data: [DONE]

""",
        )

        val usageEvent = values.single { it.usage != null }
        assertEquals(7, usageEvent.usage?.promptTokens)
        assertEquals(3, usageEvent.usage?.completionTokens)
        assertEquals(10, usageEvent.usage?.totalTokens)
        assertEquals("", usageEvent.content)
        assertEquals("", usageEvent.reasoning)
        assertFalse(usageEvent.done)
        assertNull(usageEvent.error)
        assertEquals(1, values.count { it.done })
    }

    @Test
    fun treatsNullReasoningAndContentAsEmptyText() = runTest {
        val values = stream(
            """data: {"choices":[{"delta":{"reasoning_content":null,"reasoning":null,"content":null},"finish_reason":null}],"usage":null}

data: [DONE]

""",
        )

        val nullableDelta = values.first()
        assertEquals("", nullableDelta.reasoning)
        assertEquals("", nullableDelta.content)
        assertNull(nullableDelta.error)
        assertFalse(nullableDelta.done)
        assertEquals(1, values.count { it.done })
    }

    @Test
    fun normalizesAnalysisAliasIntoReasoningChannelOnly() = runTest {
        val values = stream(
            """data: {"choices":[{"delta":{"analysis":"private analysis","content":"visible"},"finish_reason":null}]}

data: [DONE]

""",
        )

        assertEquals("private analysis", values.joinToString("") { it.reasoning })
        assertEquals("visible", values.joinToString("") { it.content })
    }

    @Test
    fun doneMarkerEmitsOneTerminalEventAndIgnoresFollowingData() = runTest {
        val values = stream(
            """data: {"choices":[{"delta":{"content":"完成"},"finish_reason":null}]}

data: [DONE]

data: this must never be parsed

""",
        )

        assertEquals("完成", values.joinToString("") { it.content })
        assertEquals(1, values.count(DeepSeekStreamDelta::done))
        assertTrue(values.none { it.error != null })
    }

    @Test
    fun acceptsOneShotMessageAndOutputTextAliases() = runTest {
        val values = stream(
            """data: {"choices":[{"message":{"content":"一次性正文"},"finish_reason":null}]}

data: {"output_text":"补充正文","choices":[]}

data: [DONE]

""",
        )

        assertEquals("一次性正文补充正文", values.joinToString("") { it.content })
        assertTrue(values.none { it.error != null })
    }

    @Test
    fun malformedRelayEventIsPreservedInsteadOfAbortingStream() = runTest {
        val values = stream(
            """data: relay raw fallback

data: {"choices":[{"delta":{"content":"正式正文"},"finish_reason":null}]}

data: [DONE]

""",
        )

        assertEquals("relay raw fallback正式正文", values.joinToString("") { it.content })
        assertTrue(values.none { it.error != null })
    }

    private suspend fun stream(body: String): List<DeepSeekStreamDelta> {
        val server = MockWebServer()
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setBody(body),
        )
        server.start()
        return try {
            val request = DeepSeekChatRequest(
                requestId = "request",
                endpoint = server.url("/").toString(),
                model = DeepSeekModel("deepseek-reasoner"),
                messages = listOf(ApiMessage(ApiRole.USER, "你好")),
                thinkingEnabled = true,
                reasoningEffort = ReasoningEffort.HIGH,
                maxTokens = 512,
                temperature = 0.7,
                topP = 0.8,
                presencePenalty = 0.1,
                frequencyPenalty = 0.2,
            )
            val values = DeepSeekClient().streamChat(request, "sk-test").toList()
            val recorded = server.takeRequest()
            assertEquals("Bearer sk-test", recorded.getHeader("Authorization"))
            assertEquals("/v1/chat/completions", recorded.path)
            val payload = JsonParser.parseString(recorded.body.readUtf8()).asJsonObject
            assertEquals(0.7, payload["temperature"].asDouble, 0.0001)
            assertEquals(0.8, payload["top_p"].asDouble, 0.0001)
            assertEquals(0.1, payload["presence_penalty"].asDouble, 0.0001)
            assertEquals(0.2, payload["frequency_penalty"].asDouble, 0.0001)
            values
        } finally {
            server.shutdown()
        }
    }
}
