package com.workflowai.gemora

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The only runtime source of expansion state for every details node. */
internal class FoldStateStore(
    private val savedStateHandle: SavedStateHandle,
) {
    private val _states = MutableStateFlow(savedStateHandle.get<Map<String, Boolean>>(STATE_KEY).orEmpty())
    val states: StateFlow<Map<String, Boolean>> = _states.asStateFlow()

    fun toggle(nodeId: String, defaultExpanded: Boolean): FoldTransition {
        var transition = FoldTransition(defaultExpanded, !defaultExpanded)
        _states.update { oldMap ->
            val oldValue = oldMap[nodeId] ?: defaultExpanded
            val newValue = !oldValue
            transition = FoldTransition(oldValue, newValue)
            val newMap = oldMap + (nodeId to newValue)
            savedStateHandle[STATE_KEY] = newMap
            newMap
        }
        return transition
    }

    /** Room is a persistence input only; it never becomes a second runtime state source. */
    fun mergePersisted(values: Map<String, Boolean>) {
        if (values.isEmpty()) return
        _states.update { oldMap ->
            val missing = values.filterKeys { it !in oldMap }
            if (missing.isEmpty()) oldMap else (oldMap + missing).also { savedStateHandle[STATE_KEY] = it }
        }
    }

    fun clearConversation(conversationId: String) {
        _states.update { oldMap ->
            val newMap = oldMap.filterKeys { !it.startsWith("$conversationId:") }
            savedStateHandle[STATE_KEY] = newMap
            newMap
        }
    }

    companion object {
        private const val STATE_KEY = "fold_states"
    }
}

internal data class FoldTransition(val oldExpanded: Boolean, val newExpanded: Boolean)
