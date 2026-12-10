package com.secure.codereviewer.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Signals that an analyze/optimize call was saved server-side.
 * The History screen watches this so an open list refreshes without being left and reopened.
 */
object HistoryEvents {
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun recordSaved() = _revision.update { it + 1 }
}
