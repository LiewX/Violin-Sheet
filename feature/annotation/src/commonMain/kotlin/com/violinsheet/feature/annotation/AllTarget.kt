package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.lassoSelects
import com.violinsheet.core.ink.strokesAt
import com.violinsheet.feature.annotation.edit.EditInput
import com.violinsheet.feature.annotation.text.TextModeState
import kotlinx.coroutines.flow.StateFlow

internal class AllTarget(
    private val toolState: StateFlow<ToolState>,
    private val history: UndoStack,
    private val lasso: LassoSelection,
    private val strokes: StateFlow<List<InkStroke>>,
    private val tools: StateFlow<InkTools>,
    private val editState: EditModeState,
    private val text: TextModeState,
    private val misfit: MisfitEditing,
    private val cycle: TapCycle,
) {
    private val on: Boolean get() = toolState.value.let { it.tool == Tool.Lasso && it.target == Target.All }

    fun inkLoop(pageIndex: Int, loop: List<Offset>) {
        if (on) return loopDone(pageIndex, loop)
        misfit.clear()
        lasso.lassoDone(pageIndex, loop)
    }

    fun inkTap(pageIndex: Int, point: Offset, slop: Float, near: Float) {
        if (!on) return lasso.tapAt(pageIndex, point, slop, near)
        if (lasso.takeTap()) tapAt(pageIndex, point, slop, near, near)
    }

    fun editInput(next: EditInput): EditInput = object : EditInput by next {
        override fun loopDone(pageIndex: Int, loop: List<Offset>) {
            if (on) return this@AllTarget.loopDone(pageIndex, loop)
            misfit.clear()
            next.loopDone(pageIndex, loop)
        }

        override fun loopTapped(pageIndex: Int, point: Offset, reach: Float) {
            if (on) return tapAt(pageIndex, point, reach, reach, reach)
            misfit.clear()
            next.loopTapped(pageIndex, point, reach)
        }
    }

    fun loopDone(pageIndex: Int, loop: List<Offset>) {
        cycle.reset()
        lasso.select(pageIndex, lassoSelects(strokes.value, pageIndex, loop, tools.value.includePartlyEnclosed))
        editState.selecting.selectInLoop(pageIndex, loop)
        text.lasso.select(text.lasso.inLoop(pageIndex, loop))
    }

    fun tapAt(pageIndex: Int, point: Offset, inkReach: Float, reach: Float, near: Float) {
        if (selectedCount() > 1) return
        val stack = strokesAt(strokes.value, pageIndex, point, inkReach).map { TapItem(TapItem.Kind.Ink, it) } +
            text.lasso.at(pageIndex, point, reach).map { TapItem(TapItem.Kind.Text, it) } +
            editState.selecting.tapStack(pageIndex, point, reach)
        val pick = cycle.next(pageIndex, point, near, stack) ?: return
        when {
            pick.kind != TapItem.Kind.Ink -> lasso.clearKeepingCycle()
            lasso.selection.value?.ids?.singleOrNull() != pick.id -> lasso.select(pageIndex, listOf(pick.id))
        }
        if (pick.kind == TapItem.Kind.Text) text.lasso.select(setOf(pick.id)) else text.lasso.clear()
        when (pick.kind) {
            TapItem.Kind.Symbol, TapItem.Kind.Cover -> editState.selecting.selectTapped(pick)
            TapItem.Kind.Ink, TapItem.Kind.Text -> editState.clearKeepingCycle()
        }
    }

    fun clear() {
        lasso.clearSelection()
        editState.clearSelection()
        text.clearSelection()
        text.lasso.clear()
    }

    fun delete() {
        if (history.groupOpen) return
        text.endTyping()
        history.together(::deleteEach)
    }

    private fun deleteEach() {
        lasso.deleteSelection()
        editState.deleteSelection()
        text.lasso.delete()
        text.deleteSelection()
    }

    fun reselectAfter(step: () -> Unit) {
        val strokesBefore = strokes.value
        val symbolsBefore = editState.symbols.value
        val coversBefore = editState.covers.value
        val boxesBefore = text.boxes.value
        step()
        val putBack = putBackPages(strokesBefore, strokes.value, { it.id }, { it.pageIndex }) +
            putBackPages(symbolsBefore, editState.symbols.value, { it.id }, { it.pageIndex }) +
            putBackPages(coversBefore, editState.covers.value, { it.id }, { it.pageIndex }) +
            putBackPages(boxesBefore, text.boxes.value, { it.id }, { it.pageIndex })
        val selected = listOfNotNull(lasso.selection.value?.pageIndex, editState.editSelection.value?.pageIndex) +
            text.lasso.selected().map { it.pageIndex }
        if ((putBack + selected).distinct().size > 1) clear()
    }

    private fun <T> putBackPages(before: List<T>, after: List<T>, id: (T) -> Long, page: (T) -> Int): List<Int> {
        val was = before.associateBy(id)
        return after.filter { was[id(it)] != it }.map(page)
    }

    private fun selectedCount(): Int {
        val edit = editState.editSelection.value
        return lasso.selection.value?.ids.orEmpty().size + edit?.ids.orEmpty().size + edit?.coverIds.orEmpty().size +
            text.lasso.ids.value.size
    }
}
