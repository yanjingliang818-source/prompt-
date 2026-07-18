package com.workflowai.gemora.core.parser

import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.ProtocolValidationReport
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.ResponseSegmentType
import com.workflowai.gemora.core.model.render.plainText
import java.util.Locale

data class UiProtocolContract(
    val profile: PromptUiProfile,
    val requiredRoots: List<String> = emptyList(),
    val requiredModules: List<String> = emptyList(),
    val requiredParticipants: List<String> = emptyList(),
    val privateParticipant: String? = null,
    val customTags: Set<String> = emptySet(),
    val maximumFollowUps: Int = 2,
) {
    val isPrivateChat: Boolean get() = !privateParticipant.isNullOrBlank()

    fun promptReminder(): String = buildString {
        append(PromptUiProfileDetector.reminder(profile))
        if (requiredRoots.isNotEmpty()) append("\n必须完整输出根结构：${requiredRoots.joinToString("、")}。")
        if (requiredModules.isNotEmpty()) append("\n模块必须按顺序出现：${requiredModules.joinToString(" → ")}。")
        if (isPrivateChat) {
            append("\n当前为私聊模式，仅由 $privateParticipant 发言；完整保留私聊页面和状态模块。")
        } else if (requiredParticipants.isNotEmpty()) {
            append("\n当前为群聊模式，本轮以下成员必须分别发言且不得遗漏：${requiredParticipants.joinToString("、")}。")
        }
        append("\n颜文字中的 < 和 > 是正文字符，必须原样输出；不得把 >w<、>///<、<3 改写为标签。")
    }
}

object UiProtocolContractCompiler {
    private val knownParticipants = listOf("Funi", "cutie", "Xingyu s", "Yuyuukkoo")
    private val privateMarker = Regex("【\\s*私聊\\s*】\\s*([^<！!。；;\\n\\r]+)", RegexOption.IGNORE_CASE)
    private val TAG_NAME = Regex("(?is)<\\s*/?\\s*([a-z][a-z0-9-]{0,47})\\b")

    fun compile(
        prompt: String,
        latestControlMetadata: String = "",
        latestUserInput: String = "",
    ): UiProtocolContract {
        val profile = PromptUiProfileDetector.detect(prompt)
        val returnsToGroup = latestUserInput.contains("【回群里】") || latestUserInput.contains("回群里")
        val privateTarget = if (returnsToGroup) null else privateMarker.find(latestControlMetadata)
            ?.groupValues?.getOrNull(1)?.trim()
            ?.let { target -> knownParticipants.firstOrNull { it.equals(target, true) } ?: target.take(40) }
        val participants = knownParticipants.filter { prompt.contains(it, ignoreCase = true) }
        val customTags = TAG_NAME.findAll(prompt)
            .map { it.groupValues[1].lowercase(Locale.ROOT) }
            .take(64)
            .toSet()
        return when (profile) {
            PromptUiProfile.FORUM -> UiProtocolContract(
                profile = profile,
                customTags = customTags,
                requiredRoots = listOf("mg-wrap"),
                requiredModules = listOf(
                    "Director's Thought Chain",
                    "Main Text + Forum UI",
                    "Memory Area",
                    "Character Archive",
                    "mg-nav",
                ),
            )
            PromptUiProfile.WECHAT -> UiProtocolContract(
                profile = profile,
                customTags = customTags,
                requiredRoots = listOf("chatpage", "statebar"),
                requiredParticipants = if (privateTarget == null) participants else emptyList(),
                privateParticipant = privateTarget,
            )
            PromptUiProfile.VISUAL_NOVEL -> UiProtocolContract(
                profile = profile,
                customTags = customTags,
                requiredRoots = listOf("ui-frame"),
                requiredModules = listOf("scene-header", "story-content", "choices-container"),
            )
            PromptUiProfile.DETAILS_DASHBOARD -> UiProtocolContract(
                profile = profile,
                customTags = customTags,
                requiredRoots = listOf("details"),
            )
            PromptUiProfile.GENERIC_STRUCTURED -> UiProtocolContract(profile = profile, customTags = customTags)
            PromptUiProfile.PLAIN -> UiProtocolContract(profile = profile, customTags = customTags)
        }
    }
}

object UiProtocolValidator {
    fun validate(
        contract: UiProtocolContract,
        document: RenderDocument,
        visibleSource: String,
        finishReason: String? = null,
        rawCharacterCount: Int = visibleSource.length,
    ): ProtocolValidationReport {
        val all = document.nodes.flatMap(::descendants)
        val bubbles = all.filterIsInstance<ChatBubbleNode>()
        val speakers = bubbles.mapNotNull(::speakerOf).distinctBy { it.lowercase(Locale.ROOT) }
        val sourceMessageCount = WX_MESSAGE.findAll(visibleSource).count() +
            CHAT_MESSAGE.findAll(visibleSource).count()
        val missingParticipants = when {
            contract.isPrivateChat -> listOfNotNull(contract.privateParticipant).filterNot { required ->
                speakers.any { it.equals(required, true) }
            }
            else -> contract.requiredParticipants.filterNot { required ->
                speakers.any { it.equals(required, true) }
            }
        }
        val missingRoots = contract.requiredRoots.filterNot { root -> hasRoot(root, all, visibleSource) }
        val context = buildString {
            append(visibleSource.lowercase(Locale.ROOT))
            append('\n')
            document.responseSegments.forEach { append(it.text.lowercase(Locale.ROOT)).append('\n') }
        }
        val missingModules = contract.requiredModules.filterNot { module ->
            val normalized = module.lowercase(Locale.ROOT)
            normalized in context || when (normalized) {
                "director's thought chain" -> document.responseSegments.any {
                    it.type == ResponseSegmentType.TEMPLATE_PROCESS
                }
                "mg-nav" -> "mg-nav" in context
                else -> false
            }
        }
        val rootPositions = contract.requiredRoots.map { root ->
            visibleSource.indexOf(root, ignoreCase = true)
        }.filter { it >= 0 }
        val modulePositions = contract.requiredModules.map { module ->
            if (module.equals("Director's Thought Chain", true)) {
                document.responseSegments.firstOrNull { it.type == ResponseSegmentType.TEMPLATE_PROCESS }
                    ?.sourceStart ?: -1
            } else {
                visibleSource.indexOf(module, ignoreCase = true)
            }
        }.filter { it >= 0 }
        val rootOrderValid = rootPositions.zipWithNext().all { (left, right) -> left <= right }
        val moduleOrderValid = modulePositions.zipWithNext().all { (left, right) -> left <= right }
        val visibleEmpty = document.visibleText.isBlank() && document.nodes.isEmpty()
        val notes = buildList {
            if (sourceMessageCount != bubbles.size) {
                add("源消息数 $sourceMessageCount 与 AST 气泡数 ${bubbles.size} 不一致")
            }
            if (finishReason.isLengthFinishReason()) add("输出达到长度上限")
            if (!rootOrderValid) add("协议根节点顺序错误")
            if (!moduleOrderValid) add("协议模块顺序错误")
            if (visibleEmpty) add("可见正文为空")
        }
        val valid = missingParticipants.isEmpty() && missingRoots.isEmpty() &&
            missingModules.isEmpty() && sourceMessageCount == bubbles.size &&
            !finishReason.isLengthFinishReason() && rootOrderValid && moduleOrderValid && !visibleEmpty
        return ProtocolValidationReport(
            isValid = valid,
            profile = contract.profile.name,
            rawCharacterCount = rawCharacterCount,
            envelopeSegmentCount = document.responseSegments.size,
            composeItemCount = document.nodes.size,
            sourceMessageCount = sourceMessageCount,
            renderedMessageCount = bubbles.size,
            speakers = speakers,
            missingParticipants = missingParticipants,
            missingRoots = missingRoots,
            missingModules = missingModules,
            notes = notes,
        )
    }

    private fun hasRoot(root: String, nodes: List<RenderNode>, source: String): Boolean = when (root) {
        "chatpage" -> nodes.filterIsInstance<ContainerNode>().any { "chatpage" in it.classNames }
        "statebar" -> nodes.filterIsInstance<DetailsNode>().any { "statebar" in it.classNames }
        "details" -> nodes.any { it is DetailsNode }
        else -> nodes.filterIsInstance<ContainerNode>().any { root in it.classNames } ||
            source.contains("class=\"$root", ignoreCase = true) ||
            source.contains("class='$root", ignoreCase = true)
    }

    private fun speakerOf(node: ChatBubbleNode): String? = node.speaker?.trim()?.takeIf(String::isNotBlank)
        ?: descendants(node).filterIsInstance<ContainerNode>()
            .firstOrNull { "wx-name" in it.classNames }
            ?.plainText()?.trim()?.takeIf(String::isNotBlank)

    private fun descendants(node: RenderNode): List<RenderNode> = listOf(node) + when (node) {
        is ContainerNode -> node.children.flatMap(::descendants)
        is ChatBubbleNode -> node.children.flatMap(::descendants)
        is DetailsNode -> (listOf(node.summary) + node.children).flatMap(::descendants)
        else -> emptyList()
    }

    private val WX_MESSAGE = Regex(
        "(?is)<\\s*div\\b[^>]*class\\s*=\\s*['\"][^'\"]*\\bwx-msg\\b[^'\"]*['\"][^>]*>",
    )
    private val CHAT_MESSAGE = Regex("(?is)<\\s*chat-message\\b")
}

fun String?.isLengthFinishReason(): Boolean = this?.trim()?.lowercase(Locale.ROOT) in setOf(
    "length", "max_tokens", "max_output_tokens",
)
