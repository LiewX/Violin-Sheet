package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.Command
import com.violinsheet.feature.annotation.TapCycle
import com.violinsheet.feature.annotation.Tool
import com.violinsheet.feature.annotation.UndoStack
import com.violinsheet.feature.annotation.edit.EditInput
import com.violinsheet.feature.annotation.edit.EditPress
import com.violinsheet.feature.annotation.edit.EditSelecting
import com.violinsheet.feature.annotation.edit.EditSelection
import com.violinsheet.feature.annotation.edit.EditTool
import com.violinsheet.feature.annotation.edit.EditTools
import com.violinsheet.feature.annotation.edit.cover.CoverEditing
import com.violinsheet.feature.annotation.edit.cover.CoverSampling
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * One open Sheet's Symbols and Edit mode's gestures on them: placing, selecting (one, or several by a loop), moving,
 * resizing (one only), reshaping a slur by its dots, recolouring, deleting and erasing, each one undo step
 * ([ReplaceSymbols]) in the ViewModel's [history], shared with Ink. Owned by AnnotationViewModel, like LassoSelection. Only Symbols of a known kind are
 * held: an unknown one is never shown, so nothing here can delete it.
 */
internal class SymbolEditing(
    private val history: UndoStack,
    tool: () -> Tool,
    private val editTool: () -> EditTool?,
    private val editTools: StateFlow<EditTools>,
    /** Saves [add] in place of the Symbols with the ids [removeIds]. */
    private val save: (removeIds: List<Long>, add: List<Symbol>, removeCoverIds: List<Long>, addCovers: List<Cover>) -> Unit,
    /** Gives a placed Symbol's id (the app's shared stroke ids). */
    private val newId: () -> Long,
    /** The colour a Symbol is placed in. */
    private val colour: () -> Int,
    /** Each Page's Symbol scale (read at each use, so a change shows at the next box). */
    private val space: SymbolSpace,
    sampling: CoverSampling,
    private val cycle: TapCycle,
    allTarget: () -> Boolean,
    allTap: (pageIndex: Int, point: Offset, reach: Float) -> Unit,
) : EditInput {
    private val _symbols = MutableStateFlow(emptyList<Symbol>())

    /** The Symbols on screen, sorted by id (= placing order, so the last is on top). */
    val symbols: StateFlow<List<Symbol>> = _symbols.asStateFlow()

    val selecting =
        EditSelecting(_symbols, tool, editTool, editTools, space, cycle, { coverEditing.waitingSymbols }) { coverEditing.covers.value }
    private val _selection = selecting.selection
    val selection: StateFlow<EditSelection?> = _selection.asStateFlow()

    /** Ids of Symbols placed while this Sheet is open: for those, memory wins over what the database load returns. */
    private val placedHere = HashSet<Long>()

    private val placement = SymbolPlacing(space) { symbol ->
        placedHere += symbol.id
        history.perform(ReplaceSymbols(emptyList(), listOf(symbol), this))
    }

    /** The Symbol under the pen while it is being placed: drawn on top, not in [symbols], not saved, not in the history. */
    val placing: StateFlow<Symbol?> = placement.symbol

    /** A slur's start after its first tap: drawn as a dot, not in [symbols], not saved, not in the history. */
    val pendingStart: StateFlow<PendingStart?> = placement.pending

    private val drag = SymbolDrag(space, ::drawn)
    private val erasing = SymbolErasing(
        _symbols, history, { remove, add -> save(remove, add, emptyList(), emptyList()) },
        { taken -> ReplaceSymbols(taken, emptyList(), this) }, space, ::drawn, { coverEditing.waitingSymbols },
    )

    val coverEditing: CoverEditing = CoverEditing(
        history, selecting, sampling, newId, _symbols, space, ::drawn,
    ) { before, after, beforeCovers, afterCovers -> ReplaceSymbols(before, after, this, beforeCovers, afterCovers) }

    private val steps = SymbolSteps(this, history, _symbols, selecting, coverEditing, placement, save)

    private val press = EditPress(
        history, editTool, editTools, newId, colour, space, _symbols, selecting, _selection, placement, drag, coverEditing,
        cycle, ::clearSelection, ::clearKeepingCycle, ::refreshSelection, allTarget, allTap,
    ) { before, after -> ReplaceSymbols(before, after, this) }

    /** A pen gesture is in progress (a drag, a placement or an erase): it is not in the history yet. */
    val busy: Boolean get() = drag.active || placement.active || erasing.busy || coverEditing.busy

    /** The saved Symbols have loaded: they go under any placed before the load landed, by id. */
    fun loaded(saved: List<Symbol>) {
        val shown = saved.filter { it.id !in placedHere && SymbolKind.fromStored(it.kind) != null }
        _symbols.update { placed -> (shown + placed).sortedBy { it.id } }
    }

    /** The Pages on screen are now [pages] (a page turn): a selection on a Page no longer shown ends. */
    fun onVisiblePages(pages: Map<Int, Size>) {
        if (pages.keys != selecting.visiblePages.keys) cycle.reset()
        selecting.visiblePages = pages
        if (placement.pending.value?.let { it.pageIndex !in pages } == true) placement.dropPending()
        val selected = _selection.value ?: return
        if (selected.pageIndex !in pages) clearSelection()
    }

    override fun penDown(pageIndex: Int, point: Offset, pageSize: Size, reach: Float, frameHit: FrameHit, frameMinSide: Float, frameGap: Float): Boolean =
        press.penDown(pageIndex, point, pageSize, reach, frameHit, frameMinSide, frameGap)

    val dragging: Boolean get() = drag.active

    fun moveSelection(pageIndex: Int, point: Offset, pageSize: Size): Boolean = press.moveSelection(pageIndex, point, pageSize)

    override fun dragTo(point: Offset) = press.dragTo(point)

    override fun penUp(upPoint: Offset, moved: Boolean, cancelled: Boolean) = press.penUp(upPoint, moved, cancelled)

    val dragBox: Rect? get() = drag.box

    fun endMove(upPoint: Offset, moved: Boolean, cancelled: Boolean, group: UndoStack.Group?) = press.penUp(upPoint, moved, cancelled, group)

    override fun beginErase() {
        if (editTool() == null) return
        beginEraseAny()
    }

    internal fun beginEraseAny() {
        clearSelection()
        erasing.begin()
    }

    override fun eraseAt(pageIndex: Int, point: Offset, reach: Float) = erasing.eraseAt(pageIndex, point, reach)

    override fun eraserOffPage() = erasing.offPage()

    override fun endErase(cancelled: Boolean) = erasing.end(cancelled)

    override fun deleteSelection() = steps.deleteSelection()

    fun recolourSelection(argb: Int) = steps.recolourSelection(argb)

    override fun loopDone(pageIndex: Int, loop: List<Offset>) = selecting.loopDone(pageIndex, loop)

    override fun loopTapped(pageIndex: Int, point: Offset, reach: Float) = selecting.loopTapped(pageIndex, point, reach)

    /**
     * A Page's Symbol scale changed: the Symbols resize where they are, and the selection's frame is rebuilt around
     * them. During a drag it waits for the lift (the drag holds the frame from pen down; the step's reselect or
     * penUp rebuilds it).
     */
    fun spaceChanged() {
        if (!drag.active && !coverEditing.active) refreshSelection()
    }

    private fun refreshSelection() = selecting.refreshSelection()

    /**
     * Also drops a placement in progress and a slur's pending start (a tool or mode switch, undo, a finger tap, an
     * erase): nothing is placed, saved or undoable.
     */
    override fun clearSelection() {
        cycle.reset()
        clearKeepingCycle()
    }

    fun clearKeepingCycle() {
        coverEditing.drop()
        drag.cancel()
        press.dropTap()
        placement.drop()
        placement.dropPending()
        _selection.value = null
    }

    /**
     * The Symbol tool's group or kind changed, to [group]: a slur's pending start goes. The selection stays unless it
     * holds a Symbol not of [group] (#34: only the chosen group's Symbols can be selected with the Symbol tool).
     */
    fun kindChanged(group: SymbolGroup) {
        placement.dropPending()
        if (!selecting.keepsAfterKindChange(group)) clearSelection()
    }

    fun swap(out: List<Symbol>, into: List<Symbol>, outCovers: List<Cover> = emptyList(), intoCovers: List<Cover> = emptyList()) =
        steps.swap(out, into, outCovers, intoCovers)

    fun paste(symbols: List<Symbol>, covers: List<Cover>, pageSize: Size, wrap: (Command) -> Command) {
        placedHere += symbols.map { it.id }
        if (covers.isEmpty()) history.perform(wrap(ReplaceSymbols(emptyList(), symbols, this)))
        else coverEditing.pasted(symbols, covers, pageSize, wrap)
    }

    fun reselect(symbols: List<Symbol>, covers: List<Cover> = emptyList()) = selecting.reselect(symbols, covers)

    private fun drawn(s: Symbol): Symbol = selecting.drawn(s)
}
