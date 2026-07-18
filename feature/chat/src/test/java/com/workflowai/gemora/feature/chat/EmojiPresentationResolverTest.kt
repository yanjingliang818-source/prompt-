package com.workflowai.gemora.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class EmojiPresentationResolverTest {
    @Test
    fun preservesPromptEmojiWithoutDuplicatingIt() {
        val presentation = EmojiPresentationResolver.panel("📊 状态信息")
        assertEquals("📊", presentation.emoji)
        assertEquals("状态信息", presentation.label)
    }

    @Test
    fun suppliesDeterministicFallbackOnlyWhenMissing() {
        assertEquals("🧠", EmojiPresentationResolver.panel("记忆区").emoji)
        assertEquals("📍", EmojiPresentationResolver.field("地址").emoji)
    }

    @Test
    fun findsPromptEmojiAfterNativeFoldMarkersAndRemovesTheMarkers() {
        val presentation = EmojiPresentationResolver.section("▼  📁 外貌特征")
        assertEquals("📁", presentation.emoji)
        assertEquals("外貌特征", presentation.label)
    }

    @Test
    fun keepsOneEmojiWhenPromptRepeatsPrefixIcons() {
        val presentation = EmojiPresentationResolver.panel("👥 👥 NPC信息")
        assertEquals("👥", presentation.emoji)
        assertEquals("NPC信息", presentation.label)
    }

    @Test
    fun preservesCompleteZwjAndFlagGraphemes() {
        assertEquals("👩🏽‍💻", EmojiPresentationResolver.panel("👩🏽‍💻 角色状态").emoji)
        assertEquals("🇨🇳", EmojiPresentationResolver.panel("🇨🇳 世界信息").emoji)
    }

    @Test
    fun sectionFallbacksCoverDashboardSemantics() {
        assertEquals("🪞", EmojiPresentationResolver.section("外貌特征").emoji)
        assertEquals("🌿", EmojiPresentationResolver.section("环境细节").emoji)
        assertEquals("⚖️", EmojiPresentationResolver.section("社会系统状态").emoji)
        assertEquals("💰", EmojiPresentationResolver.section("经济信息").emoji)
    }
}
