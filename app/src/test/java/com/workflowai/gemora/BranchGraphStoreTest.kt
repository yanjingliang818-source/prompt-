package com.workflowai.gemora

import androidx.lifecycle.SavedStateHandle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BranchGraphStoreTest {

    @Test
    fun `Test 1 - registerVersion creates group and sets active`() {
        val store = BranchGraphStore(SavedStateHandle())
        store.registerVersion("group-a", "msg-1", "parent-1")
        store.registerVersion("group-a", "msg-2", "parent-1")

        val group = store.groupFor("msg-1")
        assertNotNull("Group should exist", group)
        assertEquals(2, group!!.versionIds.size)
        assertEquals("msg-2", group.activeVersionId)
    }

    @Test
    fun `Test 2 - versionPosition returns 1-based index`() {
        val store = BranchGraphStore(SavedStateHandle())
        store.registerVersion("group-a", "v1", "parent-1")
        store.registerVersion("group-a", "v2", "parent-1")
        store.registerVersion("group-a", "v3", "parent-1")

        val pos = store.versionPosition("v2")
        assertNotNull("Should have position", pos)
        assertEquals(Pair(2, 3), pos)
    }

    @Test
    fun `Test 3 - previousVersion and nextVersion`() {
        val store = BranchGraphStore(SavedStateHandle())
        store.registerVersion("g", "v1", "p")
        store.registerVersion("g", "v2", "p")
        store.registerVersion("g", "v3", "p")

        assertNull("v1 has no previous", store.previousVersion("v1"))
        assertEquals("v1", store.previousVersion("v2"))
        assertEquals("v2", store.previousVersion("v3"))

        assertEquals("v2", store.nextVersion("v1"))
        assertEquals("v3", store.nextVersion("v2"))
        assertNull("v3 has no next", store.nextVersion("v3"))
    }

    @Test
    fun `Test 4 - switchToVersion changes active version`() {
        val store = BranchGraphStore(SavedStateHandle())
        store.registerVersion("g", "v1", "p")
        store.registerVersion("g", "v2", "p")

        assertEquals("v2", store.groupFor("v1")!!.activeVersionId)

        val switched = store.switchToVersion("g", "v1")
        assertTrue("Switch should succeed", switched)
        assertEquals("v1", store.groupFor("v1")!!.activeVersionId)
    }

    @Test
    fun `Test 5 - state survives store recreation`() {
        val handle = SavedStateHandle()
        val store1 = BranchGraphStore(handle)
        store1.registerVersion("g", "v1", "p")
        store1.registerVersion("g", "v2", "p")
        store1.switchToVersion("g", "v1")

        val store2 = BranchGraphStore(handle)
        val group = store2.groupFor("v1")
        assertNotNull("Group should survive recreation", group)
        assertEquals("v1", group!!.activeVersionId)
        assertEquals(2, group.versionIds.size)
    }

    @Test
    fun `Test 6 - restoreFromPersistence sets active version`() {
        val store = BranchGraphStore(SavedStateHandle())
        store.registerVersion("g", "v1", "p")
        store.registerVersion("g", "v2", "p")

        store.restoreFromPersistence("p", "v1")
        assertEquals("v1", store.groupFor("v1")!!.activeVersionId)
    }
}
