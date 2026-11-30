package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.UndoStack
import com.violinsheet.feature.annotation.edit.EditInput
import com.violinsheet.feature.annotation.edit.EditTool
import com.violinsheet.feature.annotation.edit.EditTools
import com.violinsheet.feature.annotation.edit.Mode
import com.violinsheet.feature.annotation.edit.missSkipsSelected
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
    private val mode: StateFlow<Mode>,
    private val editTools: StateFlow<EditTools>,
    /** Saves [add] in place of the Symbols with the ids [removeIds]. */
    private val save: (removeIds: List<Long>, add: List<Symbol>) -> Unit,
    /** Gives a placed Symbol's id (the app's shared stroke ids). */
    private val newId: () -> Long,
    /** The colour a Symbol is placed in. */
    private val colour: () -> Int,
    /** Each Page's Symbol scale (read at each use, so a change shows at the next box). */
    private val space: SymbolSpace,
) : EditInput {
    private val _symbols = MutableStateFlow(emptyList<Symbol>())

    /** The Symbols on screen, sorted by id (= placing order, so the last is on top). */
    val symbols: StateFlow<List<Symbol>> = _symbols.asStateFlow()

    private val _selection = MutableStateFlow<SymbolSelection?>(null)
    val selection: StateFlow<SymbolSelection?> = _selection.asStateFlow()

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

    private var visiblePages = emptyMap<Int, Size>()
    private val drag = SymbolDrag(space, ::drawn)
    private val erasing = SymbolErasing(_symbols, history, save, { taken -> ReplaceSymbols(taken, emptyList(), this) }, space, ::drawn)

    /** A pen gesture is in progress (a drag, a placement or an erase): it is not in the history yet. */
    val busy: Boolean get() = drag.active || placement.active || erasing.busy

    /** The saved Symbols have loaded: they go under any placed before the load landed, by id. */
    fun loaded(saved: List<Symbol>) {
        val shown = saved.filter { it.id !in placedHere && SymbolKind.fromStored(it.kind) != null }
        _symbols.update { placed -> (shown + placed).sortedBy { it.id } }
    }

    /** The Pages on screen are now [pages] (a page turn): a selection on a Page no longer shown ends. */
    fun onVisiblePages(pages: Map<Int, Size>) {
        visiblePages = pages
        if (placement.pending.value?.let { it.pageIndex !in pages } == true) placement.dropPending()
        val selected = _selection.value ?: return
        if (selected.pageIndex !in pages) clearSelection()
    }

    override fun penDown(pageIndex: Int, point: Offset, pageSize: Size, reach: Float, frameHit: FrameHit, frameMinSide: Float, frameGap: Float): Boolean {
        drag.cancel()
        placement.drop()
        val tool = editTools.value.chosen
        if (mode.value != Mode.Edit || (tool != EditTool.Symbol && tool != EditTool.Lasso)) return false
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
        val selection = _selection.value?.takeIf { it.pageIndex == pageIndex }
        val selected = selection?.let { s -> _symbols.value.filter { it.id in s.ids } }.orEmpty()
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
                // A still lift on empty space inside the frame changes nothing (7a.9, as the Ink lasso).
                frameHit is FrameHit.Corner || frameHit == FrameHit.Inside -> {
                    drag.start(selected, selection.frame, page, point, null)
                    return false
                }
                else -> Unit
            }
        }
        // With the Symbol tool the selected ones catch only on their frame (#32): next to it, a new Symbol is placed;
        // only the chosen group's Symbols are found, another group's is empty Page (#34).
        val hit = symbolAt(
            pageIndex, point, reach,
            skip = if (missSkipsSelected(tool)) selection?.ids.orEmpty() else emptySet(),
            group = if (tool == EditTool.Symbol) editTools.value.group else null,
        )
        // Decision 4: one gesture selects it and moves it; a still lift only selects.
        if (hit != null) drag.start(listOf(hit), select(hit).frame, page, point, null)
        // Decision 3: empty Page places even while a Symbol is selected; the new one shows at once (#27).
        else if (tool == EditTool.Symbol) startPlacement(pageIndex, point, page, reach)
        // The Lasso: the selection ends and a loop starts (#18: an unselected Cover will start one too).
        else {
            clearSelection()
            return true
        }
        return false
    }

    override fun dragTo(point: Offset) {
        if (placement.active) return placement.dragTo(point)
        drag.reshapeAt(point)?.let { shown -> return _selection.update { it?.reshapedTo(shown, space) } }
        val transform = drag.transformAt(point) ?: return
        _selection.update { it?.copy(preview = transform) }
    }

    override fun penUp(upPoint: Offset, moved: Boolean, cancelled: Boolean) {
        drag.end()?.let { held ->
            val transform = _selection.value?.preview
            val reshaped = _selection.value?.reshaped
            _selection.update { it?.copy(preview = null, reshaped = null) }
            // A handle drag: one step, the slur stays selected (the step's reselect); a still lift or cancel is none.
            if (reshaped != null && !cancelled && moved && reshaped != held.drawn.single()) {
                history.perform(ReplaceSymbols(held.stored, listOf(reshaped), this))
                return
            }
            // No step: the frame follows a Symbol scale that changed during the drag (spaceChanged waited for it).
            if (cancelled || !moved || transform == null || transform.isIdentity) {
                refreshSelection()
                return
            }
            // From the drawn place, so a Symbol pushed inside saves the pushed place; Undo restores the stored one (#33).
            history.perform(ReplaceSymbols(held.stored, held.drawn.map { transformed(it, transform) }, this))
            return
        }
        placement.lift(cancelled, moved)
    }

    override fun beginErase() {
        if (mode.value != Mode.Edit) return
        clearSelection()
        erasing.begin()
    }

    override fun eraseAt(pageIndex: Int, point: Offset, reach: Float) = erasing.eraseAt(pageIndex, point, reach)

    override fun eraserOffPage() = erasing.offPage()

    override fun endErase(cancelled: Boolean) = erasing.end(cancelled)

    override fun deleteSelection() {
        val selected = selectedSymbols()
        clearSelection()
        if (selected.isNotEmpty()) history.perform(ReplaceSymbols(selected, emptyList(), this))
    }

    /**
     * The selected Symbols take the colour [argb], as one undo step; they stay selected. None changing (all already
     * [argb]) is no step. Not during a pen gesture: a drag holds the Symbols as they were at pen down. A slur's pending
     * start shows [argb] too (no selection exists while it waits).
     */
    fun recolourSelection(argb: Int) {
        if (busy) return
        placement.recolourPending(argb)
        val selected = selectedSymbols()
        if (selected.none { it.colour != argb }) return
        history.perform(ReplaceSymbols(selected, selected.map { it.copy(colour = argb) }, this))
    }

    override fun loopDone(pageIndex: Int, loop: List<Offset>) {
        if (mode.value != Mode.Edit) return
        val caught = symbolsInLoop(_symbols.value.map(::drawn), pageIndex, loop, space)
        _selection.value = if (caught.isEmpty()) null else selectionOf(caught, space)
    }

    /**
     * A Page's Symbol scale changed: the Symbols resize where they are, and the selection's frame is rebuilt around
     * them. During a drag it waits for the lift (the drag holds the frame from pen down; the step's reselect or
     * penUp rebuilds it).
     */
    fun spaceChanged() {
        if (!drag.active) refreshSelection()
    }

    private fun refreshSelection() {
        val selected = selectedSymbols().map(::drawn)
        if (selected.isNotEmpty()) _selection.update { it?.copy(frame = frameAround(selected, space), ends = endsOf(selected, space)) }
    }

    /**
     * Also drops a placement in progress and a slur's pending start (a tool or mode switch, undo, a finger tap, an
     * erase): nothing is placed, saved or undoable.
     */
    override fun clearSelection() {
        drag.cancel()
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
        if (editTools.value.chosen == EditTool.Symbol && !allOf(group, selectedSymbols())) clearSelection()
    }

    /** Takes [out] out of the list and adds [into], keeping it sorted by id, and saves the change. */
    fun swap(out: List<Symbol>, into: List<Symbol>) {
        val outIds = out.mapTo(HashSet()) { it.id }
        _symbols.update { list -> (list.filter { it.id !in outIds } + into).sortedBy { it.id } }
        save(outIds.toList(), into)
    }

    /**
     * After an undo step: [symbols] are selected again (none clears the selection) only while the Symbol or Lasso
     * tool is chosen in Edit mode and they are all on one Page on screen (Decision 5, the lasso's rule; 7a.5). With
     * the Symbol tool they must also all be of the chosen group (#34).
     */
    fun reselect(symbols: List<Symbol>) {
        val tools = editTools.value
        val shows = mode.value == Mode.Edit &&
            (tools.chosen == EditTool.Lasso || (tools.chosen == EditTool.Symbol && allOf(tools.group, symbols)))
        val page = symbols.firstOrNull()?.pageIndex
        val onePage = page != null && page in visiblePages && symbols.all { it.pageIndex == page }
        _selection.value = if (shows && onePage) selectionOf(symbols.map(::drawn), space) else null
    }

    /** Pen down on empty Page with the Symbol tool: the selection ends and the chosen kind shows under the pen. */
    private fun startPlacement(pageIndex: Int, point: Offset, page: Rect, reach: Float) {
        clearSelection()
        val kind = editTools.value.kind
        placement.start(Symbol(newId(), pageIndex, kind.stored, point.x, point.y, 1f, colour()), kind, pageIndex, page, point, reach)
    }

    private fun selectedSymbols(): List<Symbol> {
        val ids = _selection.value?.ids ?: return emptyList()
        return _symbols.value.filter { it.id in ids }
    }

    /** Where [s] is drawn, hit and dragged from: pushed inside its Page (#33); stored when its Page is off screen. */
    private fun drawn(s: Symbol): Symbol =
        visiblePages[s.pageIndex]?.let { drawnOn(s, it, space) } ?: s

    private fun select(symbol: Symbol): SymbolSelection = selectionOf(listOf(drawn(symbol)), space).also { _selection.value = it }

    /**
     * The topmost (highest id) Symbol on Page [pageIndex], not in [skip], of [group] (null: any group), that a tap at
     * [point] with [reach] catches (a hairpin's wedge too, #17).
     */
    private fun symbolAt(pageIndex: Int, point: Offset, reach: Float, skip: Set<Long>, group: SymbolGroup?): Symbol? =
        _symbols.value.lastOrNull {
            it.pageIndex == pageIndex && it.id !in skip && (group == null || groupOf(it) == group) && tapTouches(drawn(it), point, reach, space)
        }

    private fun groupOf(symbol: Symbol): SymbolGroup? = SymbolKind.fromStored(symbol.kind)?.group

    private fun allOf(group: SymbolGroup, symbols: List<Symbol>): Boolean = symbols.all { groupOf(it) == group }
}
