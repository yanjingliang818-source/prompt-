package com.workflowai.gemora.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReasoningGateTest {
    @Test
    fun explicitReasoningNeverEntersFinalContent() {
        val gate = ReasoningGate()

        val first = gate.append(reasoningDelta = "内部推", contentDelta = "正式剧情")
        val second = gate.append(reasoningDelta = "理", contentDelta = "继续", endOfStream = true)

        assertEquals("内部推理", first.reasoningDelta + second.reasoningDelta)
        assertEquals("正式剧情继续", first.finalContentDelta + second.finalContentDelta)
    }

    @Test
    fun thinkAndAnalysisBlocksAreSeparatedAcrossEveryCharacterBoundary() {
        val source = "开场<think>不要显示</think>正文<ANALYSIS>也不要显示</ANALYSIS>结尾"
        val gate = ReasoningGate()
        val reasoning = StringBuilder()
        val visible = StringBuilder()

        source.forEach { char ->
            val result = gate.append(contentDelta = char.toString())
            reasoning.append(result.reasoningDelta)
            visible.append(result.finalContentDelta)
        }
        gate.finish().also {
            reasoning.append(it.reasoningDelta)
            visible.append(it.finalContentDelta)
        }

        assertEquals("开场正文结尾", visible.toString())
        assertEquals("不要显示也不要显示", reasoning.toString())
    }

    @Test
    fun reasoningBlockIsNeverVisibleEvenWhenSplitAcrossChunks() {
        val gate = ReasoningGate()
        val first = gate.append(contentDelta = "<reas")
        val second = gate.append(contentDelta = "oning>private plan</reason")
        val third = gate.append(contentDelta = "ing>正式剧情", endOfStream = true)
        assertEquals("", first.finalContentDelta + second.finalContentDelta)
        assertEquals("正式剧情", third.finalContentDelta)
        assertEquals("private plan", first.reasoningDelta + second.reasoningDelta + third.reasoningDelta)
    }

    @Test
    fun internalLabelAnalysisPrefixIsRemovedUntilExplicitBoundary() {
        val source = """
            **基础系统标签判断**：
            - 时间地点环境：是 → 触发标签：scene
            - NPC自主性：是
            ---
            **最终输出标签汇总**：
            -->
            <details><summary>当前情况</summary>正式信息</details>
            剧情开始。
        """.trimIndent()

        val cleaned = streamOneCharacterAtATime(source)

        assertFalse(cleaned.contains("基础系统标签判断"))
        assertFalse(cleaned.contains("最终输出标签汇总"))
        assertFalse(cleaned.contains("触发标签"))
        assertFalse(cleaned.contains("-->"))
        assertTrue(cleaned.startsWith("<details>"))
        assertTrue(cleaned.endsWith("剧情开始。"))
    }

    @Test
    fun safeStructuralNodeEndsMalformedInternalBlockWithoutLeakingIt() {
        val source = "提示词执行说明：\n内部步骤\n<details><summary>角色信息</summary>内容</details>"

        val cleaned = ReasoningGate.cleanFinalContent(source)

        assertEquals("<details><summary>角色信息</summary>内容</details>", cleaned)
    }

    @Test
    fun standaloneArrowAndReasoningContentLineAreRemovedButStoryIsPreserved() {
        val source = "第一幕\n-->\nreasoning_content: secret\n角色说：这里提到分析并不是内部推理。"

        val cleaned = ReasoningGate.cleanFinalContent(source)

        assertEquals("第一幕\n角色说：这里提到分析并不是内部推理。", cleaned)
    }

    @Test
    fun unknownRichTagsRemainAvailableToNativeRichParser() {
        val source = "<font color=\"#FF1493\">对白</font><details><summary>状态</summary>正常</details>"

        assertEquals(source, ReasoningGate.cleanFinalContent(source))
    }

    @Test
    fun incompleteInternalTagIsNotShownAtEndOfStream() {
        assertEquals("正文", ReasoningGate.cleanFinalContent("正文<thi"))
        assertEquals("正文<det", ReasoningGate.cleanFinalContent("正文<det"))
    }

    @Test
    fun ordinaryLessThanTextIsReleasedImmediately() {
        val gate = ReasoningGate()
        val first = gate.append(contentDelta = "比较 a < ")
        val second = gate.append(contentDelta = "b，<3，<w", endOfStream = true)
        assertEquals("比较 a < b，<3，<w", first.finalContentDelta + second.finalContentDelta)
    }

    @Test
    fun stripsPromptPlanningLeakWithoutAHeadingMarker() {
        val source = """
            后山竹林，需要详细环境描写，渲染偏僻、幽静、危险的氛围。触发标签：
            - NPC自主性：涉及复杂心理及后续行为。触发标签：
            
            ---
            
            （以上为顶部栏必须输出在正文之前）
            
            月华如练，穿过层层修竹的叶隙。
        """.trimIndent()

        val cleaned = streamOneCharacterAtATime(source)

        assertEquals("月华如练，穿过层层修竹的叶隙。", cleaned.trim())
    }

    @Test
    fun stripsExplicitHiddenStepPlanning() {
        val cleaned = streamOneCharacterAtATime(
            """
            ### 第一步：场景分析（隐藏）
            **场景性质判断**：日常互动
            **物品金钱检查**：保留设定
            ---
            <details><summary>🧠记忆区</summary>安全正文</details>
            """.trimIndent(),
        )

        assertFalse(cleaned.contains("场景分析"))
        assertTrue(cleaned.contains("记忆区"))
    }

    @Test
    fun stripsRealDataAndBaseSystemPreambleBeforeVisibleDetails() {
        val cleaned = streamOneCharacterAtATime(
            """
            **真实数据需求**（涉及具体地理/经济/法律信息）：
            - 需要数据类型：历史背景
            **【新增】基础系统标签判断**：
            ---
            <details><summary>📊当前情况</summary>安全正文</details>
            """.trimIndent(),
        )

        assertFalse(cleaned.contains("真实数据需求"))
        assertFalse(cleaned.contains("基础系统标签判断"))
        assertTrue(cleaned.contains("当前情况"))
    }

    @Test
    fun stripsSensitiveSceneDecisionPreamble() {
        val cleaned = streamOneCharacterAtATime(
            """
            **性相关场景细分**：
            - 是否合意：否
            - 判断依据：内部规则
            ---
            <details><summary>📊当前情况</summary>安全可见内容</details>
            """.trimIndent(),
        )

        assertFalse(cleaned.contains("性相关场景细分"))
        assertFalse(cleaned.contains("判断依据"))
        assertTrue(cleaned.contains("当前情况"))
    }

    @Test
    fun chatPageAndStateBarAlwaysEndInternalPreambleSuppression() {
        val source = """
            **基础系统标签判断**：
            - 内部步骤
            <chatpage><div class="wx-bubble">群聊正文</div></chatpage>
            <statebar><p>Nickname: 小雨</p></statebar>
        """.trimIndent()

        val cleaned = streamOneCharacterAtATime(source)

        assertFalse(cleaned.contains("基础系统标签判断"))
        assertTrue(cleaned.contains("<chatpage>"))
        assertTrue(cleaned.contains("群聊正文"))
        assertTrue(cleaned.contains("<statebar>"))
    }

    @Test(expected = IllegalStateException::class)
    fun finishedGateRejectsMoreChunks() {
        val gate = ReasoningGate()
        gate.finish()
        gate.append(contentDelta = "late")
    }

    private fun streamOneCharacterAtATime(source: String): String {
        val gate = ReasoningGate()
        return buildString {
            source.forEach { append(gate.append(contentDelta = it.toString()).finalContentDelta) }
            append(gate.finish().finalContentDelta)
        }
    }
}
