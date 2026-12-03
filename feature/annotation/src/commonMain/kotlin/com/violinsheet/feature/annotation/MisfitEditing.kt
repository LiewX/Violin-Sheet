package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.ink.DragKind
import com.violinsheet.core.ink.Selection
import com.violinsheet.feature.annotation.edit.EditSelection
import kotlinx.coroutines.flow.StateFlow

internal enum class Misfit { Ink, Edit }

internal fun misfitOf(state: ToolState, selection: Selection?, editSelection: EditSelection?): Misfit? = when {
    state.tool != Tool.Lasso -> null
    state.target == Target.Symbols && selection != null -> Misfit.Ink
    state.target == Target.Ink && editSelection != null -> Misfit.Edit
    else -> null
}

internal class MisfitEditing(
    private val toolState: StateFlow<ToolState>,
    private val lasso: LassoSelection,
    private val editState: EditModeState,
) {
    private var moving: Misfit? = null

    val current: Misfit? get() = misfitOf(toolState.value, lasso.selection.value, editState.editSelection.value)

    val selection: Selection? get() = lasso.selection.value
    val editSelection: EditSelection? get() = editState.editSelection.value

    fun clear() {
        when (current) {
            Misfit.Ink -> lasso.clearKeepingCycle()
            Misfit.Edit -> editState.clearKeepingCycle()
            null -> Unit
        }
    }

    fun penDown(pageIndex: Int, point: Offset, pageSize: Size) {
        val misfit = current
        val started = when (misfit) {
            Misfit.Ink -> {
                lasso.beginDrag(DragKind.Move, point, pageSize)
                lasso.dragging
            }
            Misfit.Edit -> editState.moveSelection(pageIndex, point, pageSize)
            null -> false
        }
        moving = misfit.takeIf { started }
    }

    fun dragTo(point: Offset) {
        when (moving) {
            Misfit.Ink -> lasso.dragTo(point)
            Misfit.Edit -> editState.edit.dragTo(point)
            null -> Unit
        }
    }

    fun penUp(upPoint: Offset, moved: Boolean, cancelled: Boolean): Boolean {
        val held = moving ?: return false
        moving = null
        val running = if (held == Misfit.Ink) lasso.dragging else editState.dragging
        if (!running) return false
        when (held) {
            Misfit.Ink -> lasso.endDrag(cancelled || !moved)
            Misfit.Edit -> editState.edit.penUp(upPoint, moved, cancelled)
        }
        return !moved && !cancelled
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
        }
    }
}
