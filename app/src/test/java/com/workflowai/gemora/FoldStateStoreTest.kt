package com.workflowai.gemora

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class FoldStateStoreTest {
    @Test
    fun duplicateTitlesRemainIndependentBecauseStateUsesStableNodeId() {
        val store = FoldStateStore(SavedStateHandle())
        val first = "conversation-a:message-a:offset-10:root/details[0]"
        val sameTitleSibling = "conversation-a:message-a:offset-80:root/details[1]"

        store.toggle(first, defaultExpanded = false)
        store.toggle(sameTitleSibling, defaultExpanded = true)

        assertEquals(true, store.states.value[first])
        assertEquals(false, store.states.value[sameTitleSibling])
    }

    @Test
    fun fiftyRapidClicksToggleExactlyOncePerClick() {
        val store = FoldStateStore(SavedStateHandle())
        val nodeId = "conversation-a:message-a:offset-10:root/details[0]"
        val results = (1..50).map { store.toggle(nodeId, false).newExpanded }

        assertEquals((1..50).map { it % 2 == 1 }, results)
        assertEquals(false, store.states.value[nodeId])
    }

    @Test
    fun parentAndChildSurviveStoreRecreationAndUseImmutableMaps() {
        val handle = SavedStateHandle()
        val store = FoldStateStore(handle)
        val parent = "c:m:offset-10:root/details[0]"
        val child = "c:m:offset-30:root/details[0]/details[0]"
        val before = store.states.value

        store.toggle(parent, false)
        store.toggle(child, false)
        assertNotSame(before, store.states.value)

        val recreated = FoldStateStore(handle)
        assertEquals(true, recreated.states.value[parent])
        assertEquals(true, recreated.states.value[child])
    }
}
