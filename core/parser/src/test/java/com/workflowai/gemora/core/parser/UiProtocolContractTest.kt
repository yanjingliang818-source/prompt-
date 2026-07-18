package com.workflowai.gemora.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiProtocolContractTest {
    private val wechatPrompt = """
        每轮输出 <chatpage> 与 <statebar>，使用 wx-msg。
        群成员 Funi、cutie、Xingyu s、Yuyuukkoo 每轮都需要发言。
    """.trimIndent()

    @Test
    fun forumProfileWinsOverGenericDetailsAndCompilesFiveSections() {
        val prompt = "<offline><x-panel><div class=\"mg-wrap\">Director's Thought Chain; Main Text + Forum UI; Memory Area; Character Archive; <div class=\"mg-nav\">"
        val contract = UiProtocolContractCompiler.compile(prompt)

        assertEquals(PromptUiProfile.FORUM, contract.profile)
        assertEquals("mg-wrap", contract.requiredRoots.single())
        assertEquals(5, contract.requiredModules.size)
        assertTrue("offline" in contract.customTags)
        assertTrue("x-panel" in contract.customTags)
    }

    @Test
    fun groupValidationReportsEveryMissingSpeakerWithoutInventingContent() {
        val contract = UiProtocolContractCompiler.compile(wechatPrompt)
        val source = wechatSource(listOf("Funi", "cutie"))
        val envelope = parse(source)
        val report = UiProtocolValidator.validate(contract, envelope.document, envelope.visibleSource, "stop")

        assertFalse(report.isValid)
        assertEquals(listOf("Xingyu s", "Yuyuukkoo"), report.missingParticipants)
        assertEquals(2, report.sourceMessageCount)
        assertEquals(2, report.renderedMessageCount)
    }

    @Test
    fun privateChatChecksOnlyTargetAndReturnToGroupRestoresRoster() {
        val privateContract = UiProtocolContractCompiler.compile(
            prompt = wechatPrompt,
            latestControlMetadata = "【私聊】cutie",
        )
        assertTrue(privateContract.isPrivateChat)
        assertEquals("cutie", privateContract.privateParticipant)
        val privateEnvelope = parse(wechatSource(listOf("cutie")))
        assertTrue(UiProtocolValidator.validate(privateContract, privateEnvelope.document, privateEnvelope.visibleSource).isValid)

        val groupContract = UiProtocolContractCompiler.compile(
            prompt = wechatPrompt,
            latestControlMetadata = "【私聊】cutie",
            latestUserInput = "【回群里】",
        )
        assertFalse(groupContract.isPrivateChat)
        assertEquals(listOf("Funi", "cutie", "Xingyu s", "Yuyuukkoo"), groupContract.requiredParticipants)
    }

    @Test
    fun lengthFinishReasonAlwaysRequiresContinuation() {
        val contract = UiProtocolContractCompiler.compile(wechatPrompt)
        val envelope = parse(wechatSource(listOf("Funi", "cutie", "Xingyu s", "Yuyuukkoo")))
        val report = UiProtocolValidator.validate(contract, envelope.document, envelope.visibleSource, "length")

        assertFalse(report.isValid)
        assertTrue(report.notes.any { it.contains("长度") })
    }

    private fun parse(source: String) = ResponseEnvelopeParser(ParserOptions(messageId = "contract")).run {
        source.chunked(3).forEach(::append)
        finish()
    }

    private fun wechatSource(speakers: List<String>): String = buildString {
        append("<chatpage><div class=\"wx-frame\"><div class=\"wx-body\">")
        speakers.forEach { speaker ->
            append("<div class=\"wx-msg wx-left\"><div class=\"wx-name\">")
            append(speaker)
            append("</div><div class=\"wx-bubble\">发言</div></div>")
        }
        append("</div></div></chatpage><statebar><summary>🧠记忆</summary>完整</statebar>")
    }
}
