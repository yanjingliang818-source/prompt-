package com.workflowai.gemora.feature.chat

import com.workflowai.gemora.core.model.render.ContainerNode

/** Native roles shared by the supported prompt vocabularies. */
internal enum class SemanticUiRole {
    FORUM_ROOT,
    FORUM_POST,
    FORUM_COMMENT,
    FORUM_META,
    FORUM_TAG,
    FORUM_BIO,
    FORUM_NOTICE,
    FORUM_NAV,
    SITUATION_PANEL,
    INFO_ROW,
    PANEL_CONTENT,
    PANEL_SECTION,
    SECTION_TITLE,
    STACKED_GRID,
    TABLE,
    TABLE_GROUP,
    TABLE_ROW,
    TABLE_CELL,
    PROGRESS_TRACK,
    PROGRESS_FILL,
    CHOICE_GROUP,
    STATIC_CHOICE,
    GENERIC,
}

internal object SemanticUiRoleResolver {
    fun resolve(node: ContainerNode): SemanticUiRole {
        val classes = node.classNames
        return when {
            "mg-wrap" in classes -> SemanticUiRole.FORUM_ROOT
            classes.any { it in FORUM_NAV_CLASSES } -> SemanticUiRole.FORUM_NAV
            classes.any { it in FORUM_POST_CLASSES } -> SemanticUiRole.FORUM_POST
            classes.any { it in FORUM_COMMENT_CLASSES } -> SemanticUiRole.FORUM_COMMENT
            classes.any { it in FORUM_META_CLASSES } -> SemanticUiRole.FORUM_META
            classes.any { it in FORUM_TAG_CLASSES } -> SemanticUiRole.FORUM_TAG
            classes.any { it in FORUM_BIO_CLASSES } -> SemanticUiRole.FORUM_BIO
            classes.any { it in FORUM_NOTICE_CLASSES } -> SemanticUiRole.FORUM_NOTICE
            classes.any { it in SITUATION_CLASSES } -> SemanticUiRole.SITUATION_PANEL
            "info-row" in classes -> SemanticUiRole.INFO_ROW
            classes.any { it in SECTION_TITLE_CLASSES } -> SemanticUiRole.SECTION_TITLE
            classes.any { it in CHOICE_CLASSES } -> SemanticUiRole.STATIC_CHOICE
            classes.any { it in CHOICE_GROUP_CLASSES } -> SemanticUiRole.CHOICE_GROUP
            classes.any { it in PROGRESS_FILL_CLASSES } -> SemanticUiRole.PROGRESS_FILL
            classes.any { it in PROGRESS_TRACK_CLASSES } ||
                (classes.any { it == "bar" } && node.children.any(::isProgressFill)) -> SemanticUiRole.PROGRESS_TRACK
            classes.any { it in TABLE_CELL_CLASSES } -> SemanticUiRole.TABLE_CELL
            classes.any { it in TABLE_ROW_CLASSES } -> SemanticUiRole.TABLE_ROW
            classes.any { it in TABLE_GROUP_CLASSES } -> SemanticUiRole.TABLE_GROUP
            classes.any { it in TABLE_CLASSES } -> SemanticUiRole.TABLE
            classes.any { it in GRID_CLASSES } -> SemanticUiRole.STACKED_GRID
            classes.any { it in PANEL_CONTENT_CLASSES } -> SemanticUiRole.PANEL_CONTENT
            classes.any { it in PANEL_SECTION_CLASSES } -> SemanticUiRole.PANEL_SECTION
            else -> SemanticUiRole.GENERIC
        }
    }

    private fun isProgressFill(node: com.workflowai.gemora.core.model.render.RenderNode): Boolean =
        node is ContainerNode && node.classNames.any { it in PROGRESS_FILL_CLASSES }

    private val SITUATION_CLASSES = setOf("situation-panel", "current-situation")
    private val FORUM_NAV_CLASSES = setOf("mg-nav", "forum-nav", "action-options")
    private val FORUM_POST_CLASSES = setOf("mg-post", "forum-post", "timeline-post", "post-card")
    private val FORUM_COMMENT_CLASSES = setOf("mg-comment", "forum-comment", "comment-item", "comments")
    private val FORUM_META_CLASSES = setOf("mg-meta", "forum-meta", "online-status", "post-time")
    private val FORUM_TAG_CLASSES = setOf("mg-tag", "forum-tag", "hashtag", "tags")
    private val FORUM_BIO_CLASSES = setOf("mg-bio", "forum-bio", "profile-bio")
    private val FORUM_NOTICE_CLASSES = setOf("mg-dm", "dm-notice", "private-message", "forum-notice")
    private val SECTION_TITLE_CLASSES = setOf(
        "section-title", "panel-title", "sub-title", "subheading", "category-title",
    )
    private val PANEL_CONTENT_CLASSES = setOf("panel-content", "details-content", "card-content")
    private val PANEL_SECTION_CLASSES = setOf(
        "collapsible-panel", "npc-card", "env-panel", "environment-panel", "memory-core",
        "memory-panel", "social-panel", "status-panel", "finance-panel", "body-parts-grid",
    )
    private val GRID_CLASSES = setOf(
        "info-grid", "finance-grid", "status-bars", "body-parts-grid", "stats-grid", "data-grid",
    )
    private val TABLE_CLASSES = setOf("semantic-table", "mem-table", "memory-table", "data-table")
    private val TABLE_GROUP_CLASSES = setOf("semantic-table-group", "table-head", "table-body")
    private val TABLE_ROW_CLASSES = setOf("semantic-table-row", "table-row")
    private val TABLE_CELL_CLASSES = setOf("semantic-table-cell", "semantic-table-header-cell", "table-cell")
    private val PROGRESS_TRACK_CLASSES = setOf("progress-bar", "progress-track", "bar-track")
    private val PROGRESS_FILL_CLASSES = setOf("fill", "progress-fill", "bar-in", "wx-bar-in")
    private val CHOICE_GROUP_CLASSES = setOf("choices-container", "choice-container", "actions-container")
    private val CHOICE_CLASSES = setOf("choice-btn", "choice-button", "static-choice")
}
