package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.ink.rectInsideLasso
import com.violinsheet.feature.annotation.edit.symbol.FIT_TOLERANCE
import com.violinsheet.feature.annotation.unionOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class TextLassoSelection(
    private val boxes: StateFlow<List<TextBox>>,
    private val visiblePages: () -> Set<Int>,
    private val replace: (before: List<TextBox>, after: List<TextBox>) -> Unit,
    private val show: (TextBox) -> Unit,
) {
    private val _ids = MutableStateFlow(emptySet<Long>())
    val ids: StateFlow<Set<Long>> = _ids.asStateFlow()

    var shown: ((TextBox) -> Rect?)? = null

    private var dragged: List<TextBox>? = null

    val dragging: Boolean get() = dragged != null

    fun shownBox(): Rect? {
        val shown = shown ?: return null
        return unionOf(selected().mapNotNull(shown))
    }

    fun beginDrag(): Boolean {
        dragged = selected().takeIf { it.isNotEmpty() }
        return dragged != null
    }

    fun dragTo(translation: Offset) {
        dragged?.forEach { show(it.copy(x = it.x + translation.x, y = it.y + translation.y)) }
    }

    fun endDrag(cancelled: Boolean) {
        val before = dragged ?: return
        dragged = null
        if (cancelled) return before.forEach(show)
        val ids = before.mapTo(HashSet()) { it.id }
        replace(before, boxes.value.filter { it.id in ids })
    }

    fun inLoop(pageIndex: Int, loop: List<Offset>): Set<Long> =
        shownOn(pageIndex).filter { (_, rect) -> rectInsideLasso(rect.deflate(FIT_TOLERANCE), loop) }.mapTo(LinkedHashSet()) { it.first.id }

    fun at(pageIndex: Int, point: Offset, reach: Float): List<Long> =
        shownOn(pageIndex).filter { (_, rect) -> rect.inflate(reach).contains(point) }.map { it.first.id }.sortedDescending()

    fun select(ids: Set<Long>) {
        _ids.value = ids
    }

    fun selected(): List<TextBox> {
        val now = _ids.value
        if (now.isEmpty()) return emptyList()
        return boxes.value.filter { it.id in now }
    }

    fun reselect(back: List<TextBox>) {
        val page = back.firstOrNull()?.pageIndex
        val onePage = page != null && page in visiblePages() && back.all { it.pageIndex == page }
        _ids.value = if (onePage) back.mapTo(LinkedHashSet()) { it.id } else emptySet()
    }

    fun onVisiblePages(pages: Set<Int>) {
        if (selected().any { it.pageIndex !in pages }) clear()
    }

    fun delete() {
        val picked = selected()
        clear()
        if (picked.isNotEmpty()) replace(picked, emptyList())
    }

    fun clear() {
        _ids.value = emptySet()
    }

    private fun shownOn(pageIndex: Int): List<Pair<TextBox, Rect>> {
        val shown = shown ?: return emptyList()
        return boxes.value.filter { it.pageIndex == pageIndex }.mapNotNull { box -> shown(box)?.let { box to it } }
    }
}
