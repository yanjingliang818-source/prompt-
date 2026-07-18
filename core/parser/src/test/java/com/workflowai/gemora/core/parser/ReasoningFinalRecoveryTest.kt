package com.workflowai.gemora.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningFinalRecoveryTest {
    @Test
    fun structuredFinalMisroutedToReasoningIsRecovered() {
        val input = "内部计划\n<info><time>傍晚</time></info><details><summary>状态栏</summary>完整内容</details>"
        val recovered = ReasoningFinalRecovery.recover(input)
        assertTrue(recovered.startsWith("<info>"))
        assertTrue(recovered.contains("状态栏"))
        assertEquals("内部计划", ReasoningFinalRecovery.remainingReasoning(input, recovered))
    }

    @Test
    fun longNarrativeMisroutedToReasoningIsRecovered() {
        val input = "她推开窗，夜风吹起窗帘。\n「你终于来了。」她的声音很轻，但每一个字都清晰地落在安静的房间里。你向前走了一步，看见桌上还放着两杯温热的茶。"
        assertEquals(input, ReasoningFinalRecovery.recover(input))
    }

    @Test
    fun purePlanningIsNeverPromoted() {
        val input = "基础系统标签判断\n触发标签：场景\n判断依据：用户输入\n转化方案：先分析再输出，此处只是模型内部的长篇规划内容，不应被当成用户可见正文。"
        assertEquals("", ReasoningFinalRecovery.recover(input))
    }

    @Test
    fun shortFinalReturnedOnlyInReasoningIsNotLostAtCompletion() {
        val finalAnswer = "我在等你开始今天的故事。"
        assertEquals(finalAnswer, ReasoningFinalRecovery.recoverAtEnd(finalAnswer))
    }
}
