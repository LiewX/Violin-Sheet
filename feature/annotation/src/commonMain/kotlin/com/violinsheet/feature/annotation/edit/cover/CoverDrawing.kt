package com.violinsheet.feature.annotation.edit.cover

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CoverDraft(val pageIndex: Int, val rect: Rect)

internal data class CoverStart(val pageIndex: Int, val page: Rect, val from: Offset)

internal class CoverDrawing(private val touched: (pageIndex: Int, rect: Rect) -> Set<Long>) {
    private val _draft = MutableStateFlow<CoverDraft?>(null)

    val draft: StateFlow<CoverDraft?> = _draft.asStateFlow()

    private val _erasing = MutableStateFlow(emptySet<Long>())

    val erasing: StateFlow<Set<Long>> = _erasing.asStateFlow()

    var start: CoverStart? = null
        private set

    val active: Boolean get() = start != null

    fun start(pageIndex: Int, page: Rect, from: Offset) {
        start = CoverStart(pageIndex, page, from)
        _draft.value = null
        _erasing.value = emptySet()
    }

    fun dragTo(point: Offset) {
        val s = start ?: return
        val rect = dragRect(s.from, point, s.page)
        _draft.value = CoverDraft(s.pageIndex, rect)
        _erasing.value = touched(s.pageIndex, rect)
    }

    fun end(upPoint: Offset): Pair<CoverStart, Rect>? {
        val s = start ?: return null
        drop()
        return s to dragRect(s.from, upPoint, s.page)
    }

    fun drop() {
        start = null
        _draft.value = null
        _erasing.value = emptySet()
    }
}
