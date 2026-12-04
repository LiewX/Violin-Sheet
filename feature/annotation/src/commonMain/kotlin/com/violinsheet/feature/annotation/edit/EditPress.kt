package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.TapCycle
import com.violinsheet.feature.annotation.UndoStack
import com.violinsheet.feature.annotation.edit.cover.CoverEditing
import com.violinsheet.feature.annotation.edit.cover.transformed
import com.violinsheet.feature.annotation.edit.symbol.ReplaceSymbols
import com.violinsheet.feature.annotation.edit.symbol.SlurHandle
import com.violinsheet.feature.annotation.edit.symbol.SymbolDrag
import com.violinsheet.feature.annotation.edit.symbol.SymbolPlacing
import com.violinsheet.feature.annotation.edit.symbol.SymbolSpace
import com.violinsheet.feature.annotation.edit.symbol.reshapedTo
import com.violinsheet.feature.annotation.edit.symbol.transformed
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

internal class EditPress(
    private val history: UndoStack,
    private val editTool: () -> EditTool?,
    private val editTools: StateFlow<EditTools>,
    private val newId: () -> Long,
    private val colour: () -> Int,
    private val space: SymbolSpace,
    private val symbols: StateFlow<List<Symbol>>,
    private val selecting: EditSelecting,
    private val selectionState: MutableStateFlow<EditSelection?>,
    private val placement: SymbolPlacing,
    private val drag: SymbolDrag,
    private val coverEditing: CoverEditing,
    private val cycle: TapCycle,
    private val clearSelection: () -> Unit,
    private val clearKeepingCycle: () -> Unit,
    private val refreshSelection: () -> Unit,
    private val allTarget: () -> Boolean,
    private val allTap: (pageIndex: Int, point: Offset, reach: Float) -> Unit,
    private val replace: (List<Symbol>, List<Symbol>) -> ReplaceSymbols,
) {
    private var symbolOverCover: Symbol? = null

    private var lassoTap: LassoTap? = null

    fun dropTap() {
        symbolOverCover = null
        lassoTap = null
    }

    fun penDown(pageIndex: Int, point: Offset, pageSize: Size, reach: Float, frameHit: FrameHit, frameMinSide: Float, frameGap: Float): Boolean {
        drag.cancel()
        placement.drop()
        dropTap()
        val tool = editTool()
        val all = tool == EditTool.Lasso && allTarget()
        if (tool == EditTool.Lasso) lassoTap = LassoTap(pageIndex, point, reach, all)
        if (tool == EditTool.Cover) {
            coverPenDown(pageIndex, point, pageSize, reach, frameHit)
            return false
        }
        if (tool == null || tool == EditTool.Eraser) return false
        val page = Rect(Offset.Zero, pageSize)
        // A slur's second tap on its start's Page ends it there, whatever is under the pen (#16 Q4); on another Page
        // the start goes and this pen down is a first one.
        val pending = placement.pending.value
        if (pending != null) {
            if (pending.pageIndex == pageIndex && tool == EditTool.Symbol) {
                placement.startEnd(newId(), colour(), page, point, reach)
                return false
            }
            placement.dropPending()
        }
        val selection = selectionState.value?.takeIf { it.pageIndex == pageIndex }
        if (selection != null && selection.coverIds.isNotEmpty() && frameHit != FrameHit.Outside) {
            moveOrResizeCovers(selection, point, pageSize, reach, frameHit)
            return false
        }
        val selected = selection?.let { s -> symbols.value.filter { it.id in s.ids } }.orEmpty()
        if (frameHit != FrameHit.Outside && selected.any { it.id in coverEditing.waitingSymbols }) return false
        if (selection != null && selected.isNotEmpty()) {
            val endHandle = (frameHit as? FrameHit.Corner)?.let { hit ->
                SlurHandle.entries.getOrNull(hit.index)?.takeIf { selection.ends?.shape?.handles?.contains(it) == true }
            }
            when {
                // A slur or hairpin alone: its dots are its handles, corner index = SlurHandle (#16 Q3, #17).
                endHandle != null -> {
                    drag.startReshape(selected.single(), endHandle, page, point)
                    return false
                }
                // Several only move: their corners are no handles (the pen layer sends Inside there anyway).
                frameHit is FrameHit.Corner && selection.resizable -> {
                    drag.start(selected, selection.frame, page, point, frameHit.index, frameMinSide, frameGap)
                    return false
                }
                frameHit is FrameHit.Corner || frameHit == FrameHit.Inside -> {
                    drag.start(selected, selection.frame, page, point, null)
                    return false
                }
                else -> Unit
            }
        }
        // With the Symbol tool the selected ones catch only on their frame (#32): next to it, a new Symbol is placed;
        // only the chosen group's Symbols are found, another group's is empty Page (#34).
        val hit = if (all) null else selecting.symbolAt(
            pageIndex, point, reach,
            skip = if (missSkipsSelected(tool)) selection?.ids.orEmpty() else emptySet(),
            group = if (tool == EditTool.Symbol) editTools.value.group else null,
        )
        if (hit != null && hit.id in coverEditing.waitingSymbols) return false
        if (hit != null) {
            lassoTap?.selectedAnother = selection?.ids != setOf(hit.id) || selection.coverIds.isNotEmpty()
            drag.start(listOf(hit), selecting.select(hit).frame, page, point, null)
        }
        // Decision 3: empty Page places even while a Symbol is selected; the new one shows at once (#27).
        else if (tool == EditTool.Symbol) startPlacement(pageIndex, point, page, reach)
        // The Lasso: the selection ends and a loop starts.
        else {
            // Not clearSelection, which resets the cycle: its next tap may land here, just off the frame.
            clearKeepingCycle()
            return true
        }
        return false
    }

    fun dragTo(point: Offset) {
        if (coverEditing.active) return coverEditing.dragTo(point)
        if (placement.active) return placement.dragTo(point)
        drag.reshapeAt(point)?.let { shown -> return selectionState.update { it?.reshapedTo(shown, space) } }
        val transform = drag.transformAt(point) ?: return
        selectionState.update { it?.copy(preview = transform) }
    }

    fun penUp(upPoint: Offset, moved: Boolean, cancelled: Boolean, group: UndoStack.Group? = null) {
        if (symbolOverCover != null && !moved && !cancelled) {
            clearSelection()
            return group?.close() ?: Unit
        }
        val tap = lassoTap?.takeIf { !moved && !cancelled && (drag.active || coverEditing.active) }
        val changed = if (cancelled) lassoTap?.selectedAnother == true else moved
        lassoTap = null
        if (changed) cycle.reset()
        var waits = false
        endGesture(upPoint, moved, cancelled) {
            waits = true
            group
        }
        if (!waits) group?.close()
        if (tap == null) return
        if (tap.all) allTap(tap.pageIndex, tap.point, tap.reach) else selecting.tapped(tap.pageIndex, tap.point, tap.reach)
    }

    private fun endGesture(upPoint: Offset, moved: Boolean, cancelled: Boolean, coverGroup: () -> UndoStack.Group?) {
        if (coverEditing.active) return coverEditing.penUp(upPoint, moved, cancelled)
        drag.end()?.let { held ->
            val transform = selectionState.value?.preview
            val reshaped = selectionState.value?.reshaped
            selectionState.update { it?.copy(preview = null, reshaped = null) }
            // A handle drag: one step, the slur stays selected (the step's reselect); a still lift or cancel is none.
            if (reshaped != null && !cancelled && moved && reshaped != held.drawn.single()) {
                history.perform(replace(held.stored, listOf(reshaped)))
                return
            }
            // No step: the frame follows a Symbol scale that changed during the drag (spaceChanged waited for it).
            if (cancelled || !moved || transform == null || transform.isIdentity) {
                refreshSelection()
                return
            }
            // From the drawn place, so a Symbol pushed inside saves the pushed place; Undo restores the stored one (#33).
            val after = held.drawn.map { transformed(it, transform) }
            if (held.covers.isNotEmpty()) {
                coverEditing.moved(held.stored, after, held.covers, held.covers.map { it.transformed(transform) }, held.page.size, coverGroup())
            } else {
                history.perform(replace(held.stored, after))
            }
            return
        }
        placement.lift(cancelled, moved)
    }

    private fun coverPenDown(pageIndex: Int, point: Offset, pageSize: Size, reach: Float, frameHit: FrameHit) {
        val selection = selectionState.value?.takeIf { it.pageIndex == pageIndex && it.coverIds.isNotEmpty() }
        if (selection == null || frameHit == FrameHit.Outside) return coverEditing.penDown(pageIndex, point, pageSize, reach)
        moveOrResizeCovers(selection, point, pageSize, reach, frameHit)
    }

    fun moveSelection(pageIndex: Int, point: Offset, pageSize: Size): Boolean {
        drag.cancel()
        placement.drop()
        dropTap()
        val selection = selectionState.value?.takeIf { it.pageIndex == pageIndex } ?: return false
        val selected = selecting.selectedSymbols()
        val covers = coverEditing.covers.value.filter { it.id in selection.coverIds }
        if (selected.isEmpty() && covers.isEmpty()) return false
        if (covers.isNotEmpty() && coverEditing.sampleRunning) return false
        if (selected.any { it.id in coverEditing.waitingSymbols }) return false
        drag.start(selected, selection.frame, Rect(Offset.Zero, pageSize), point, null, covers = covers)
        return true
    }

    private fun moveOrResizeCovers(selection: EditSelection, point: Offset, pageSize: Size, reach: Float, frameHit: FrameHit) {
        if (coverEditing.sampleRunning) return
        if (selection.resizable && editTool() == EditTool.Cover) symbolOverCover = selecting.symbolAt(selection.pageIndex, point, reach, skip = emptySet(), group = null)
        val covers = coverEditing.covers.value.filter { it.id in selection.coverIds }
        if (frameHit is FrameHit.Corner && selection.resizable) {
            return coverEditing.startResize(covers.single(), frameHit.index, pageSize, point)
        }
        drag.start(selecting.selectedSymbols(), selection.frame, Rect(Offset.Zero, pageSize), point, null, covers = covers)
    }

    /** Pen down on empty Page with the Symbol tool: the selection ends and the chosen kind shows under the pen. */
    private fun startPlacement(pageIndex: Int, point: Offset, page: Rect, reach: Float) {
        clearSelection()
        val kind = editTools.value.kind
        placement.start(Symbol(newId(), pageIndex, kind.stored, point.x, point.y, 1f, colour()), kind, pageIndex, page, point, reach)
    }

    private class LassoTap(val pageIndex: Int, val point: Offset, val reach: Float, val all: Boolean) {
        var selectedAnother = false
    }
}
