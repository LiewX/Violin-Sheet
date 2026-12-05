package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.PASTE_STEP
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.inkBounds
import com.violinsheet.core.ink.pastePlacement
import com.violinsheet.feature.annotation.edit.cover.rect
import com.violinsheet.feature.annotation.edit.cover.transformed
import com.violinsheet.feature.annotation.edit.symbol.boxOf
import com.violinsheet.feature.annotation.edit.symbol.pushedInside
import com.violinsheet.feature.annotation.edit.symbol.transformed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class Clipboard(
    private val history: UndoStack,
    private val strokes: StateFlow<List<InkStroke>>,
    private val lasso: LassoSelection,
    private val edit: EditModeState,
    private val newId: () -> Long,
) {
    private var copied: Copied? = null
    private val _canPaste = MutableStateFlow(false)

    val canPaste: StateFlow<Boolean> = _canPaste.asStateFlow()

    private var visiblePages = emptyMap<Int, Size>()

    private var lastPenPage: Int? = null

    fun onVisiblePages(pages: Map<Int, Size>) {
        visiblePages = pages
    }

    fun onPenDown(pageIndex: Int) {
        lastPenPage = pageIndex
    }

    fun copy() {
        copied = inkCopy() ?: editCopy() ?: return
        _canPaste.value = true
    }

    private fun inkCopy(): InkCopy? {
        val selection = lasso.selection.value ?: return null
        val ids = selection.ids.toHashSet()
        val picked = strokes.value.filter { it.id in ids }
        return if (picked.isEmpty()) null else InkCopy(picked, selection.frame, selection.pageIndex)
    }

    private fun editCopy(): EditCopy? {
        val selection = edit.editSelection.value ?: return null
        val (symbols, covers) = edit.copied()
        return if (symbols.isEmpty() && covers.isEmpty()) null else EditCopy(symbols, covers, selection.pageIndex)
    }

    fun paste() {
        val copy = copied ?: return
        val target = lastPenPage?.takeIf { it in visiblePages } ?: visiblePages.keys.minOrNull() ?: return
        val pageSize = visiblePages.getValue(target)
        val onSource = target == copy.sourcePage
        val offset = if (onSource) Offset(PASTE_STEP, PASTE_STEP) * (copy.pastes + 1).toFloat() else Offset.Zero
        val wrap = { command: Command -> PasteStep(command, copy.takeIf { onSource }) }
        when (copy) {
            is InkCopy -> {
                val t = pastePlacement(inkBounds(copy.strokes), pageSize, offset)
                val pasted = copy.strokes.map { t.apply(it).copy(id = newId(), pageIndex = target) }
                history.perform(wrap(lasso.pasteCommand(pasted, copy.frame.transformed(t))))
            }
            is EditCopy -> pasteEdit(copy, target, pageSize, offset, wrap)
        }
    }

    private fun pasteEdit(copy: EditCopy, target: Int, pageSize: Size, offset: Offset, wrap: (Command) -> Command) {
        val space = edit.symbolSpace(target)
        val moved = copy.symbols.map { it.copy(pageIndex = target) }
        val box = unionOf(moved.map { boxOf(it, space) } + copy.covers.map { it.rect }) ?: return
        val t = pastePlacement(box, pageSize, offset)
        val page = Rect(Offset.Zero, pageSize)
        val symbols = moved.map { pushedInside(transformed(it, t), page, space).copy(id = newId()) }
        val covers = copy.covers.map { it.transformed(t).copy(id = newId(), pageIndex = target) }
        edit.paste(symbols, covers, pageSize, wrap)
    }

    private sealed class Copied(val sourcePage: Int) {
        var pastes = 0
    }

    private class InkCopy(val strokes: List<InkStroke>, val frame: SelectionFrame, sourcePage: Int) : Copied(sourcePage)

    private class EditCopy(val symbols: List<Symbol>, val covers: List<Cover>, sourcePage: Int) : Copied(sourcePage)

    private class PasteStep(private val inner: Command, private val onSourceOf: Copied?) : Command {
        override fun apply() {
            onSourceOf?.let { it.pastes++ }
            inner.apply()
        }

        override fun revert() {
            onSourceOf?.let { it.pastes-- }
            inner.revert()
        }
    }
}
