package com.workflowai.gemora.core.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.google.gson.Gson
import com.workflowai.gemora.core.model.render.AgeNode
import com.workflowai.gemora.core.model.render.ApartmentInfoCardNode
import com.workflowai.gemora.core.model.render.ArgbColor
import com.workflowai.gemora.core.model.render.BubbleSide
import com.workflowai.gemora.core.model.render.CardNode
import com.workflowai.gemora.core.model.render.ChatBubbleNode
import com.workflowai.gemora.core.model.render.CodeBlockNode
import com.workflowai.gemora.core.model.render.ColoredTextNode
import com.workflowai.gemora.core.model.render.ContainerDirection
import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.DetailsNode
import com.workflowai.gemora.core.model.render.DetailsTheme
import com.workflowai.gemora.core.model.render.DividerNode
import com.workflowai.gemora.core.model.render.FontWeight
import com.workflowai.gemora.core.model.render.GenderNode
import com.workflowai.gemora.core.model.render.GenericCustomContainerNode
import com.workflowai.gemora.core.model.render.HeadingNode
import com.workflowai.gemora.core.model.render.IdentitySummaryNode
import com.workflowai.gemora.core.model.render.InlineTextStyle
import com.workflowai.gemora.core.model.render.LabeledFieldNode
import com.workflowai.gemora.core.model.render.LineBreakNode
import com.workflowai.gemora.core.model.render.LinearGradientStyle
import com.workflowai.gemora.core.model.render.ListItem
import com.workflowai.gemora.core.model.render.ListNode
import com.workflowai.gemora.core.model.render.OpeningStatusNode
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.ProfileFieldGroupNode
import com.workflowai.gemora.core.model.render.ProfileNameNode
import com.workflowai.gemora.core.model.render.ProtocolValidationReport
import com.workflowai.gemora.core.model.render.RemoteImageNode
import com.workflowai.gemora.core.model.render.RenderDocument
import com.workflowai.gemora.core.model.render.RenderNode
import com.workflowai.gemora.core.model.render.ResponseSegment
import com.workflowai.gemora.core.model.render.ResponseSegmentPlacement
import com.workflowai.gemora.core.model.render.ResponseSegmentSyntax
import com.workflowai.gemora.core.model.render.ResponseSegmentType
import com.workflowai.gemora.core.model.render.RoomInfoItemNode
import com.workflowai.gemora.core.model.render.SectionTitleNode
import com.workflowai.gemora.core.model.render.SummaryNode
import com.workflowai.gemora.core.model.render.TextAlignment
import com.workflowai.gemora.core.model.render.UserProfileCardNode
import com.workflowai.gemora.core.model.render.UserProfileRootNode
import com.workflowai.gemora.core.model.render.ViewpointHeaderNode
import com.workflowai.gemora.core.model.render.VisualStyle
import java.net.URI

/**
 * The only codec allowed to put a RenderDocument in Room.  It is deliberately
 * explicit instead of relying on Gson's reflective sealed-interface handling:
 * the persisted shape is versioned, bounded, and rejects unknown node types.
 */
object PersistedRenderDocumentCodec {
    private const val SCHEMA_VERSION = 2
    private const val MAX_DEPTH = 64
    private val gson = Gson()

    fun encode(document: RenderDocument): String = JsonObject().apply {
        addProperty("schemaVersion", SCHEMA_VERSION)
        add("nodes", document.nodes.toJsonArray())
        add("responseSegments", document.responseSegments.toSegmentJsonArray())
        document.validation?.let { add("validation", validationToJson(it)) }
        addProperty("fallbackText", document.fallbackText)
        addProperty("metadataConsumed", document.metadataConsumed)
        add("diagnostics", document.diagnostics.toStringJsonArray())
        addProperty("isComplete", document.isComplete)
    }.let(gson::toJson)

    fun decodeOrNull(payload: String?): RenderDocument? = runCatching {
        if (payload.isNullOrBlank()) return null
        val root = JsonParser.parseString(payload).asObject()
        val schemaVersion = root.int("schemaVersion")
        require(schemaVersion in 1..SCHEMA_VERSION)
        RenderDocument(
            nodes = root.array("nodes").map { nodeFromJson(it.asObject(), 0) },
            responseSegments = if (schemaVersion >= 2) {
                root.arrayOrEmpty("responseSegments").map { segmentFromJson(it.asObject()) }
            } else emptyList(),
            validation = if (schemaVersion >= 2) root.obj("validation")?.let(::validationFromJson) else null,
            fallbackText = root.string("fallbackText") ?: "",
            metadataConsumed = root.bool("metadataConsumed"),
            diagnostics = root.array("diagnostics").map { it.asString },
            isComplete = root.bool("isComplete"),
        )
    }.getOrNull()

    private fun List<RenderNode>.toJsonArray(): JsonArray = JsonArray().also { array ->
        forEach { array.add(nodeToJson(it)) }
    }

    private fun List<ResponseSegment>.toSegmentJsonArray(): JsonArray = JsonArray().also { array ->
        forEach { segment ->
            array.add(JsonObject().apply {
                addProperty("id", segment.id)
                addProperty("type", segment.type.name)
                addProperty("syntax", segment.syntax.name)
                addProperty("text", segment.text)
                addProperty("placement", segment.placement.name)
                addProperty("sourceStart", segment.sourceStart)
                addProperty("sourceEnd", segment.sourceEnd)
                addProperty("complete", segment.complete)
            })
        }
    }

    private fun segmentFromJson(value: JsonObject): ResponseSegment = ResponseSegment(
        id = value.string("id") ?: error("missing response segment id"),
        type = enumValue(value.string("type")),
        syntax = enumValue(value.string("syntax")),
        text = value.string("text")?.take(MAX_SEGMENT_CHARACTERS) ?: "",
        placement = enumValue(value.string("placement")),
        sourceStart = value.int("sourceStart", -1),
        sourceEnd = value.int("sourceEnd", -1),
        complete = value.boolOrDefault("complete", true),
    )

    private fun validationToJson(value: ProtocolValidationReport) = JsonObject().apply {
        addProperty("isValid", value.isValid)
        addProperty("profile", value.profile)
        addProperty("rawCharacterCount", value.rawCharacterCount)
        addProperty("envelopeSegmentCount", value.envelopeSegmentCount)
        addProperty("composeItemCount", value.composeItemCount)
        addProperty("sourceMessageCount", value.sourceMessageCount)
        addProperty("renderedMessageCount", value.renderedMessageCount)
        add("speakers", value.speakers.toStringJsonArray())
        add("missingParticipants", value.missingParticipants.toStringJsonArray())
        add("missingRoots", value.missingRoots.toStringJsonArray())
        add("missingModules", value.missingModules.toStringJsonArray())
        add("notes", value.notes.toStringJsonArray())
    }

    private fun validationFromJson(value: JsonObject) = ProtocolValidationReport(
        isValid = value.boolOrDefault("isValid", true),
        profile = value.string("profile") ?: "PLAIN",
        rawCharacterCount = value.int("rawCharacterCount"),
        envelopeSegmentCount = value.int("envelopeSegmentCount"),
        composeItemCount = value.int("composeItemCount"),
        sourceMessageCount = value.int("sourceMessageCount"),
        renderedMessageCount = value.int("renderedMessageCount"),
        speakers = value.arrayOrEmpty("speakers").map { it.asString },
        missingParticipants = value.arrayOrEmpty("missingParticipants").map { it.asString },
        missingRoots = value.arrayOrEmpty("missingRoots").map { it.asString },
        missingModules = value.arrayOrEmpty("missingModules").map { it.asString },
        notes = value.arrayOrEmpty("notes").map { it.asString },
    )

    private fun List<String>.toStringJsonArray(): JsonArray = JsonArray().also { array ->
        forEach(array::add)
    }

    private fun nodeToJson(node: RenderNode): JsonObject = when (node) {
        is PlainTextNode -> json("plain", node.id).apply {
            addProperty("text", node.text); add("style", inlineStyleToJson(node.style))
        }
        is ColoredTextNode -> json("colored", node.id).apply {
            addProperty("text", node.text); add("color", colorToJson(node.color)); add("style", inlineStyleToJson(node.style))
        }
        is HeadingNode -> json("heading", node.id).apply {
            addProperty("level", node.level); add("children", node.children.toJsonArray())
        }
        is ListNode -> json("list", node.id).apply {
            addProperty("ordered", node.ordered)
            add("items", JsonArray().also { array -> node.items.forEach { item ->
                array.add(json("item", item.id).apply { add("children", item.children.toJsonArray()) })
            } })
        }
        is DividerNode -> json("divider", node.id).apply { add("style", styleToJson(node.style)) }
        is SummaryNode -> json("summary", node.id).apply { add("children", node.children.toJsonArray()) }
        is DetailsNode -> json("details", node.id).apply {
            add("classNames", node.classNames.toJsonArray())
            add("summary", nodeToJson(node.summary))
            add("children", node.children.toJsonArray())
            addProperty("theme", node.theme.name)
            addProperty("initiallyExpanded", node.initiallyExpanded)
            add("style", styleToJson(node.style))
            addProperty("parserPath", node.parserPath)
            addProperty("startOffset", node.startOffset)
        }
        is CodeBlockNode -> json("code", node.id).apply { addProperty("text", node.text) }
        is CardNode -> json("card", node.id).apply {
            add("classNames", node.classNames.toJsonArray()); add("children", node.children.toJsonArray()); add("style", styleToJson(node.style))
        }
        is ChatBubbleNode -> json("chatBubble", node.id).apply {
            node.speaker?.let { addProperty("speaker", it) }
            addProperty("side", node.side.name); add("children", node.children.toJsonArray()); add("style", styleToJson(node.style))
        }
        is ContainerNode -> json("container", node.id).apply {
            add("classNames", node.classNames.toJsonArray()); addProperty("direction", node.direction.name)
            add("children", node.children.toJsonArray()); add("style", styleToJson(node.style))
        }
        is RemoteImageNode -> json("remoteImage", node.id).apply {
            require(URI(node.url).scheme.equals("https", true)); addProperty("url", node.url)
            addProperty("description", node.description)
            add("classNames", node.classNames.toJsonArray())
        }
        is LineBreakNode -> json("lineBreak", node.id)
        is OpeningStatusNode -> json("openingStatus", node.id).apply {
            putNullable("date", node.date); putNullable("time", node.time); putNullable("location", node.location)
            putNullable("environment", node.environment); putNullable("weather", node.weather)
            putNullable("world", node.world); putNullable("event", node.event)
            addProperty("title", node.title); putNullable("bodyText", node.bodyText)
        }
        is UserProfileRootNode -> styledChildren("userProfileRoot", node.id, node.children, node.style)
        is UserProfileCardNode -> styledChildren("userProfileCard", node.id, node.children, node.style)
        is ViewpointHeaderNode -> styledChildren("viewpointHeader", node.id, node.children, node.style)
        is IdentitySummaryNode -> styledChildren("identitySummary", node.id, node.children, node.style)
        is ProfileNameNode -> styledText("profileName", node.id, node.text, node.style)
        is GenderNode -> styledText("gender", node.id, node.text, node.style)
        is AgeNode -> styledText("age", node.id, node.text, node.style)
        is ProfileFieldGroupNode -> styledChildren("profileFieldGroup", node.id, node.children, node.style)
        is LabeledFieldNode -> json("labeledField", node.id).apply {
            putNullable("label", node.label); add("children", node.children.toJsonArray()); add("style", styleToJson(node.style))
        }
        is ApartmentInfoCardNode -> styledChildren("apartmentInfo", node.id, node.children, node.style)
        is SectionTitleNode -> styledText("sectionTitle", node.id, node.text, node.style)
        is RoomInfoItemNode -> styledChildren("roomInfoItem", node.id, node.children, node.style)
        is GenericCustomContainerNode -> json("genericCustom", node.id).apply {
            addProperty("tagName", node.tagName); add("children", node.children.toJsonArray()); add("style", styleToJson(node.style))
        }
    }

    private fun styledChildren(type: String, id: String, children: List<RenderNode>, style: VisualStyle) =
        json(type, id).apply { add("children", children.toJsonArray()); add("style", styleToJson(style)) }

    private fun styledText(type: String, id: String, text: String, style: VisualStyle) =
        json(type, id).apply { addProperty("text", text); add("style", styleToJson(style)) }

    private fun nodeFromJson(value: JsonObject, depth: Int): RenderNode {
        require(depth <= MAX_DEPTH)
        val type = value.string("type") ?: error("missing node type")
        val id = value.string("id") ?: error("missing node id")
        fun children() = value.array("children").map { nodeFromJson(it.asObject(), depth + 1) }
        fun style() = styleFromJson(value.obj("style"))
        return when (type) {
            "plain" -> PlainTextNode(id, value.string("text") ?: "", inlineStyleFromJson(value.obj("style")))
            "colored" -> ColoredTextNode(id, value.string("text") ?: "", colorFromJson(value.get("color")) ?: error("missing color"), inlineStyleFromJson(value.obj("style")))
            "heading" -> HeadingNode(id, value.int("level"), children())
            "list" -> ListNode(id, value.bool("ordered"), value.array("items").map { item ->
                val obj = item.asObject(); ListItem(obj.string("id") ?: error("missing list item id"), obj.array("children").map { nodeFromJson(it.asObject(), depth + 1) })
            })
            "divider" -> DividerNode(id, style())
            "summary" -> SummaryNode(id, children())
            "details" -> DetailsNode(id, value.strings("classNames"), nodeFromJson(value.obj("summary") ?: error("missing summary"), depth + 1) as SummaryNode,
                children(), enumValue(value.string("theme")), value.bool("initiallyExpanded"), style(), value.string("parserPath") ?: "", value.int("startOffset", -1))
            "code" -> CodeBlockNode(id, value.string("text") ?: "")
            "card" -> CardNode(id, value.strings("classNames"), children(), style())
            "chatBubble" -> ChatBubbleNode(id, value.string("speaker"), enumValue(value.string("side")), children(), style())
            "container" -> ContainerNode(id, value.strings("classNames"), enumValue(value.string("direction")), children(), style())
            "remoteImage" -> {
                val url = value.string("url") ?: error("missing image url")
                require(URI(url).scheme.equals("https", true))
                RemoteImageNode(id, url, value.string("description") ?: "", value.strings("classNames"))
            }
            "lineBreak" -> LineBreakNode(id)
            "openingStatus" -> OpeningStatusNode(
                id = id,
                date = value.string("date"),
                time = value.string("time"),
                location = value.string("location"),
                environment = value.string("environment"),
                weather = value.string("weather"),
                world = value.string("world"),
                event = value.string("event"),
                title = value.string("title") ?: "当前情况",
                bodyText = value.string("bodyText"),
            )
            "userProfileRoot" -> UserProfileRootNode(id, children(), style())
            "userProfileCard" -> UserProfileCardNode(id, children(), style())
            "viewpointHeader" -> ViewpointHeaderNode(id, children(), style())
            "identitySummary" -> IdentitySummaryNode(id, children(), style())
            "profileName" -> ProfileNameNode(id, value.string("text") ?: "", style())
            "gender" -> GenderNode(id, value.string("text") ?: "", style())
            "age" -> AgeNode(id, value.string("text") ?: "", style())
            "profileFieldGroup" -> ProfileFieldGroupNode(id, children(), style())
            "labeledField" -> LabeledFieldNode(id, value.string("label"), children(), style())
            "apartmentInfo" -> ApartmentInfoCardNode(id, children(), style())
            "sectionTitle" -> SectionTitleNode(id, value.string("text") ?: "", style())
            "roomInfoItem" -> RoomInfoItemNode(id, children(), style())
            "genericCustom" -> GenericCustomContainerNode(id, value.string("tagName") ?: error("missing tag name"), children(), style())
            else -> error("unknown node type: $type")
        }
    }

    private fun styleToJson(style: VisualStyle): JsonObject = json("style", "").apply {
        putNullable("foreground", style.foreground?.let(::colorToJson)); putNullable("background", style.background?.let(::colorToJson))
        putNullable("gradient", style.gradient?.let(::gradientToJson)); putNullable("borderColor", style.borderColor?.let(::colorToJson))
        putNullable("borderWidthDp", style.borderWidthDp); putNullable("cornerRadiusDp", style.cornerRadiusDp); putNullable("paddingDp", style.paddingDp)
        putNullable("marginVerticalDp", style.marginVerticalDp); putNullable("horizontalAlignment", style.horizontalAlignment?.name); putNullable("alpha", style.alpha)
        putNullable("widthFraction", style.widthFraction)
    }

    private fun styleFromJson(value: JsonObject?): VisualStyle {
        if (value == null) return VisualStyle()
        fun bounded(name: String, min: Float, max: Float) = value.number(name)?.toFloat()?.also { require(it in min..max) }
        return VisualStyle(
            foreground = colorFromJson(value.get("foreground")),
            background = colorFromJson(value.get("background")),
            gradient = gradientFromJson(value.obj("gradient")),
            borderColor = colorFromJson(value.get("borderColor")),
            borderWidthDp = bounded("borderWidthDp", 0f, 8f),
            cornerRadiusDp = bounded("cornerRadiusDp", 0f, 40f),
            paddingDp = bounded("paddingDp", 0f, 32f),
            marginVerticalDp = bounded("marginVerticalDp", 0f, 32f),
            horizontalAlignment = value.string("horizontalAlignment")?.let { enumValue(it) },
            alpha = bounded("alpha", 0f, 1f),
            widthFraction = bounded("widthFraction", 0f, 1f),
        )
    }

    private fun inlineStyleToJson(style: InlineTextStyle) = json("inlineStyle", "").apply {
        putNullable("fontSizeSp", style.fontSizeSp); addProperty("weight", style.weight.name); addProperty("italic", style.italic); addProperty("underline", style.underline); putNullable("lineHeightSp", style.lineHeightSp); putNullable("alignment", style.alignment?.name)
    }

    private fun inlineStyleFromJson(value: JsonObject?): InlineTextStyle {
        if (value == null) return InlineTextStyle()
        fun positive(name: String) = value.number(name)?.toFloat()?.also { require(it in 0f..96f) }
        return InlineTextStyle(positive("fontSizeSp"), enumValue(value.string("weight")), value.bool("italic"), value.bool("underline"), positive("lineHeightSp"), value.string("alignment")?.let { enumValue(it) })
    }

    private fun gradientToJson(value: LinearGradientStyle) = json("gradient", "").apply { add("start", colorToJson(value.start)); add("end", colorToJson(value.end)); addProperty("angleDegrees", value.angleDegrees) }
    private fun gradientFromJson(value: JsonObject?): LinearGradientStyle? = value?.let { LinearGradientStyle(colorFromJson(it.get("start")) ?: error("missing gradient start"), colorFromJson(it.get("end")) ?: error("missing gradient end"), it.number("angleDegrees")!!.toFloat().also { angle -> require(angle in 0f..360f) }) }
    private fun colorToJson(value: ArgbColor) = JsonPrimitive(value.toHexString())
    private fun colorFromJson(value: JsonElement?): ArgbColor? = value?.takeUnless { it.isJsonNull }?.let { ArgbColor.parseOrNull(it.asString) ?: error("invalid color") }

    private fun json(type: String, id: String) = JsonObject().apply { addProperty("type", type); if (id.isNotEmpty()) addProperty("id", id) }
    private fun JsonObject.putNullable(name: String, value: Any?) {
        add(name, when (value) {
            null -> JsonNull.INSTANCE
            is JsonElement -> value
            is Number -> JsonPrimitive(value)
            is Boolean -> JsonPrimitive(value)
            is Char -> JsonPrimitive(value)
            else -> JsonPrimitive(value.toString())
        })
    }
    private fun Set<String>.toJsonArray() = JsonArray().also { forEach(it::add) }
    private fun JsonElement.asObject() = asJsonObject
    private fun JsonObject.obj(name: String): JsonObject? = get(name)?.takeUnless { it.isJsonNull }?.asJsonObject
    private fun JsonObject.array(name: String): JsonArray = getAsJsonArray(name)
    private fun JsonObject.arrayOrEmpty(name: String): JsonArray =
        get(name)?.takeUnless { it.isJsonNull }?.asJsonArray ?: JsonArray()
    private fun JsonObject.string(name: String): String? = get(name)?.takeUnless { it.isJsonNull }?.asString
    private fun JsonObject.number(name: String): Number? = get(name)?.takeUnless { it.isJsonNull }?.asNumber
    private fun JsonObject.int(name: String, default: Int = 0) = number(name)?.toInt() ?: default
    private fun JsonObject.bool(name: String) = get(name)?.takeUnless { it.isJsonNull }?.asBoolean ?: false
    private fun JsonObject.boolOrDefault(name: String, default: Boolean) =
        get(name)?.takeUnless { it.isJsonNull }?.asBoolean ?: default
    private inline fun <reified T : Enum<T>> enumValue(value: String?): T = enumValues<T>().first { it.name == value }
    private fun JsonObject.strings(name: String): Set<String> = array(name).map { it.asString }.toSet()

    private const val MAX_SEGMENT_CHARACTERS = 128_000
}
