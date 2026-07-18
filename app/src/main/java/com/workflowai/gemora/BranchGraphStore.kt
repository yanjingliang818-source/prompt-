package com.workflowai.gemora

import androidx.lifecycle.SavedStateHandle
import com.workflowai.gemora.core.model.BranchGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Single source of truth for message version / branch state.
 *
 * Tracks which version of each branch group is active. Supports:
 * - Editing old user messages (creates new sibling version)
 * - Regenerating AI replies (creates new sibling version)
 * - Left/right arrow switching between versions
 * - Persistence across process death via SavedStateHandle
 */
internal class BranchGraphStore(
    private val savedStateHandle: SavedStateHandle,
) {
    private val _branchGroups = MutableStateFlow(
        savedStateHandle.get<Map<String, BranchGroup>>(BRANCH_KEY).orEmpty()
    )
    val branchGroups: StateFlow<Map<String, BranchGroup>> = _branchGroups.asStateFlow()

    /** All sibling version IDs for a given parent message. */
    fun siblingVersions(parentMessageId: String): List<String> {
        val group = _branchGroups.value.entries.firstOrNull {
            parentMessageId in it.value.versionIds
        } ?: return listOf(parentMessageId)
        return group.value.versionIds
    }

    /** Active version ID for the group containing the given message. */
    fun activeVersionFor(messageId: String): String? {
        for ((_, group) in _branchGroups.value) {
            if (messageId in group.versionIds) return group.activeVersionId
        }
        return null
    }

    /** Current version index (1-based) and total count for display. */
    fun versionPosition(messageId: String): Pair<Int, Int>? {
        for ((_, group) in _branchGroups.value) {
            val idx = group.versionIds.indexOf(messageId)
            if (idx >= 0) return (idx + 1) to group.versionIds.size
        }
        return null
    }

    /** Register a new version in a branch group. Creates the group if needed. */
    fun registerVersion(
        branchGroupId: String,
        versionId: String,
        parentMessageId: String,
    ) {
        _branchGroups.update { current ->
            val existing = current[branchGroupId]
            val newGroup = if (existing != null) {
                existing.copy(
                    versionIds = existing.versionIds + versionId,
                    activeVersionId = versionId,
                )
            } else {
                BranchGroup(
                    id = branchGroupId,
                    versionIds = listOf(versionId),
                    activeVersionId = versionId,
                )
            }
            val updated = current + (branchGroupId to newGroup)
            savedStateHandle[BRANCH_KEY] = updated
            updated
        }
    }

    /** Switch to a specific version within a group. */
    fun switchToVersion(branchGroupId: String, versionId: String): Boolean {
        val group = _branchGroups.value[branchGroupId] ?: return false
        if (versionId !in group.versionIds) return false
        _branchGroups.update { current ->
            val updated = current + (branchGroupId to group.copy(activeVersionId = versionId))
            savedStateHandle[BRANCH_KEY] = updated
            updated
        }
        return true
    }

    /** Get the branch group for a message. */
    fun groupFor(messageId: String): BranchGroup? {
        for ((_, group) in _branchGroups.value) {
            if (messageId in group.versionIds) return group
        }
        return null
    }

    /** Get the previous version ID in the group, or null if at start. */
    fun previousVersion(messageId: String): String? {
        for ((_, group) in _branchGroups.value) {
            val idx = group.versionIds.indexOf(messageId)
            if (idx > 0) return group.versionIds[idx - 1]
        }
        return null
    }

    /** Get the next version ID in the group, or null if at end. */
    fun nextVersion(messageId: String): String? {
        for ((_, group) in _branchGroups.value) {
            val idx = group.versionIds.indexOf(messageId)
            if (idx >= 0 && idx < group.versionIds.size - 1) return group.versionIds[idx + 1]
        }
        return null
    }

    /** Restore active version from database persistence. */
    fun restoreFromPersistence(parentMessageId: String, activeVersionId: String) {
        val existing = _branchGroups.value.entries.firstOrNull {
            activeVersionId in it.value.versionIds || parentMessageId in it.value.versionIds
        }
        if (existing != null) {
            _branchGroups.update { current ->
                val updated = current + (existing.key to existing.value.copy(activeVersionId = activeVersionId))
                savedStateHandle[BRANCH_KEY] = updated
                updated
            }
        } else {
            // Create a new group from persisted data
            registerVersion(parentMessageId, activeVersionId, parentMessageId)
        }
    }

    companion object {
        private const val BRANCH_KEY = "branch_groups"
    }
}
