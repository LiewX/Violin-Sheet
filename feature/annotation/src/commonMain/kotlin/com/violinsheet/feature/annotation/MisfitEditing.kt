package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.ink.DragKind
import com.violinsheet.core.ink.Selection
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.StrokeTransform
import com.violinsheet.core.ink.move
import com.violinsheet.feature.annotation.edit.EditSelection
import com.violinsheet.feature.annotation.text.TextLassoSelection
import kotlinx.coroutines.flow.StateFlow

internal enum class Selected { Ink, Edit, Text }

internal data class Misfit(val kinds: Set<Selected>) {
    companion object {
        val Ink = Misfit(setOf(Selected.Ink))
        val Edit = Misfit(setOf(Selected.Edit))
        val Text = Misfit(setOf(Selected.Text))
    }
}

internal fun misfitOf(state: ToolState, selection: Selection?, editSelection: EditSelection?, textIds: Set<Long> = emptySet()): Misfit? {
    if (state.tool != Tool.Lasso) return null
    val kinds = buildSet {
        if (selection != null) add(Selected.Ink)
        if (editSelection != null) add(Selected.Edit)
        if (textIds.isNotEmpty()) add(Selected.Text)
    }
    val fits = when (kinds) {
        emptySet<Selected>() -> true
        Misfit.Ink.kinds -> state.target != Target.Symbols
        Misfit.Edit.kinds -> state.target != Target.Ink
        else -> false
    }
    return if (fits) null else Misfit(kinds)
}

internal fun unionOf(boxes: List<Rect>): Rect? = boxes.reduceOrNull { a, b ->
    Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
}

private fun SelectionFrame.shownWith(preview: StrokeTransform?): SelectionFrame = preview?.let(::transformed) ?: this

private fun SelectionFrame.bounds(): Rect = corners().let { c ->
    Rect(c.minOf { it.x }, c.minOf { it.y }, c.maxOf { it.x }, c.maxOf { it.y })
}

internal class MisfitEditing(
    private val toolState: StateFlow<ToolState>,
    private val history: UndoStack,
    private val lasso: LassoSelection,
    private val editState: EditModeState,
    private val textLasso: () -> TextLassoSelection,
    private val tapAll: (pageIndex: Int, point: Offset, inkReach: Float, near: Float) -> Unit,
) {
    private class GroupMove(val kinds: Set<Selected>, val start: Offset, val page: Rect, val box: Rect)

    private var moving: GroupMove? = null

    val current: Misfit? get() = misfitOf(toolState.value, lasso.selection.value, editState.editSelection.value, textLasso().ids.value)

    val selection: Selection? get() = lasso.selection.value
    val editSelection: EditSelection? get() = editState.editSelection.value

    fun clear() {
        val kinds = current?.kinds ?: return
        if (Selected.Ink in kinds) lasso.clearKeepingCycle()
        if (Selected.Edit in kinds) editState.clearKeepingCycle()
        if (Selected.Text in kinds) textLasso().clear()
    }

    fun unionFrame(): Pair<Int, SelectionFrame>? {
        val text = textLasso()
        val pageIndex = selection?.pageIndex ?: editSelection?.pageIndex ?: text.selected().firstOrNull()?.pageIndex ?: return null
        val ink = selection?.let { it.frame.shownWith(it.preview) }
        val edit = editSelection?.let { it.frame.shownWith(it.preview) }
        val box = unionOf(listOfNotNull(ink?.bounds(), edit?.bounds(), text.shownBox())) ?: return null
        return pageIndex to SelectionFrame(box.center, box.size / 2f, 0f)
    }

    fun penDown(pageIndex: Int, point: Offset, pageSize: Size) {
        moving = null
        val kinds = current?.kinds ?: return
        if (history.groupOpen) return
        if (Selected.Edit in kinds && !editState.moveSelection(pageIndex, point, pageSize)) return
        if (Selected.Ink in kinds) lasso.beginDrag(DragKind.Move, point, pageSize)
        if (Selected.Text in kinds) textLasso().beginDrag()
        val boxes = listOfNotNull(
            lasso.dragBox.takeIf { Selected.Ink in kinds },
            editState.dragBox.takeIf { Selected.Edit in kinds },
            textLasso().takeIf { Selected.Text in kinds && it.dragging }?.shownBox(),
        )
        val box = unionOf(boxes) ?: return end(kinds, point, moved = false, cancelled = true, group = null)
        moving = GroupMove(kinds, point, Rect(Offset.Zero, pageSize), box)
    }

    fun dragTo(point: Offset) {
        val group = moving ?: return
        val translation = move(group.box, group.page, point - group.start).translation
        val at = group.start + translation
        if (Selected.Ink in group.kinds) lasso.dragTo(at)
        if (Selected.Edit in group.kinds) editState.edit.dragTo(at)
        if (Selected.Text in group.kinds) textLasso().dragTo(translation)
    }

    fun penUp(upPoint: Offset, moved: Boolean, cancelled: Boolean): Boolean {
        val held = moving ?: return false
        moving = null
        val running = (Selected.Ink in held.kinds && lasso.dragging) ||
            (Selected.Edit in held.kinds && editState.dragging) ||
            (Selected.Text in held.kinds && textLasso().dragging)
        if (!running) return false
        val group = history.openGroup()
        end(held.kinds, upPoint, moved, cancelled, group)
        group.stopGathering()
        return !moved && !cancelled
    }

    private fun end(kinds: Set<Selected>, upPoint: Offset, moved: Boolean, cancelled: Boolean, group: UndoStack.Group?) {
        if (Selected.Ink in kinds) lasso.endDrag(cancelled || !moved)
        if (Selected.Text in kinds) textLasso().endDrag(cancelled || !moved)
        if (Selected.Edit in kinds && editState.dragging) editState.endMove(upPoint, moved, cancelled, group) else group?.close()
    }

    fun tapAt(pageIndex: Int, point: Offset, inkReach: Float, near: Float) {
        when (current) {
            Misfit.Ink -> {
                if (selection.let { it != null && it.ids.size > 1 }) return
                editState.edit.loopTapped(pageIndex, point, near)
                if (editSelection != null) lasso.clearKeepingCycle()
            }
            Misfit.Edit -> {
                if (editSelection.let { it != null && it.ids.size + it.coverIds.size > 1 }) return
                lasso.penDownOutside()
                lasso.tapAt(pageIndex, point, inkReach, near)
                if (selection != null) editState.clearKeepingCycle()
            }
            null -> Unit
            else -> when {
                toolState.value.target == Target.All -> tapAll(pageIndex, point, inkReach, near)
                current == Misfit.Text -> tapPastText(pageIndex, point, inkReach, near)
            }
        }
    }

    private fun tapPastText(pageIndex: Int, point: Offset, inkReach: Float, near: Float) {
        val text = textLasso()
        val held = text.ids.value
        if (held.size > 1) return
        text.clear()
        if (toolState.value.target == Target.Ink) {
            lasso.penDownOutside()
            lasso.tapAt(pageIndex, point, inkReach, near)
        } else {
            editState.edit.loopTapped(pageIndex, point, near)
        }
        if (selection == null && editSelection == null) text.select(held)
    }
}
