package com.workflowai.gemora.feature.chat

import com.workflowai.gemora.core.model.render.ContainerNode
import com.workflowai.gemora.core.model.render.PlainTextNode
import com.workflowai.gemora.core.model.render.VisualStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class SemanticUiRoleResolverTest {
    @Test
    fun mapsAllSupportedDashboardFamiliesToNativeRoles() {
        assertRole("situation-panel", SemanticUiRole.SITUATION_PANEL)
        assertRole("npc-card", SemanticUiRole.PANEL_SECTION)
        assertRole("memory-core", SemanticUiRole.PANEL_SECTION)
        assertRole("finance-grid", SemanticUiRole.STACKED_GRID)
        assertRole("mem-table", SemanticUiRole.TABLE)
        assertRole("semantic-table-row", SemanticUiRole.TABLE_ROW)
        assertRole("semantic-table-cell", SemanticUiRole.TABLE_CELL)
        assertRole("choices-container", SemanticUiRole.CHOICE_GROUP)
        assertRole("choice-btn", SemanticUiRole.STATIC_CHOICE)
        assertRole("mg-wrap", SemanticUiRole.FORUM_ROOT)
        assertRole("mg-post", SemanticUiRole.FORUM_POST)
        assertRole("mg-comment", SemanticUiRole.FORUM_COMMENT)
        assertRole("mg-tag", SemanticUiRole.FORUM_TAG)
        assertRole("mg-nav", SemanticUiRole.FORUM_NAV)
    }

    @Test
    fun recognizesProgressOnlyAsAStaticNativeIndicator() {
        val fill = ContainerNode("fill", setOf("fill"), children = emptyList(), style = VisualStyle(widthFraction = 0.42f))
        val track = ContainerNode("track", setOf("bar"), children = listOf(fill))
        assertEquals(SemanticUiRole.PROGRESS_TRACK, SemanticUiRoleResolver.resolve(track))
        assertEquals(SemanticUiRole.PROGRESS_FILL, SemanticUiRoleResolver.resolve(fill))
    }

    private fun assertRole(className: String, expected: SemanticUiRole) {
        val node = ContainerNode("node", setOf(className), children = listOf(PlainTextNode("text", "内容")))
        assertEquals(expected, SemanticUiRoleResolver.resolve(node))
    }
}
