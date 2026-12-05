package com.violinsheet.feature.annotation.edit.cover

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.feature.annotation.Command
import com.violinsheet.feature.annotation.UndoStack
import com.violinsheet.feature.annotation.edit.EditSelecting
import com.violinsheet.feature.annotation.edit.symbol.SymbolSpace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal class CoverEditing(
    private val history: UndoStack,
    private val selecting: EditSelecting,
    private val sampling: CoverSampling,
    private val newId: () -> Long,
    private val symbols: MutableStateFlow<List<Symbol>>,
    private val space: SymbolSpace,
    private val drawn: (Symbol) -> Symbol,
    private val step: (
        before: List<Symbol>,
        after: List<Symbol>,
        beforeCovers: List<Cover>,
        afterCovers: List<Cover>,
    ) -> Command,
) {
    private val _covers = MutableStateFlow(emptyList<Cover>())

    val covers: StateFlow<List<Cover>> = _covers.asStateFlow()

    private val placedHere = HashSet<Long>()

    private val drawing = CoverDrawing { pageIndex, rect -> erasedBy(pageIndex, rect).mapTo(HashSet()) { it.id } }

    val draft: StateFlow<CoverDraft?> = drawing.draft

    val faded: StateFlow<Set<Long>> = drawing.erasing

    private var tapReach = 0f

    private var resize: Resize? = null

    val active: Boolean get() = drawing.active || resize != null

    val busy: Boolean get() = active || sampling.busy

    val sampleRunning: Boolean get() = sampling.busy

    // The running step puts these back by id when the colour arrives, so no other gesture may change them before.
    var waitingSymbols = emptySet<Long>()
        private set

    fun loaded(saved: List<Cover>) {
        val shown = saved.filter { it.id !in placedHere }
        _covers.update { drawn -> (shown + drawn).sortedBy { it.id } }
    }

    fun penDown(pageIndex: Int, point: Offset, pageSize: Size, reach: Float) {
        if (waitingSymbols.isNotEmpty()) return
        tapReach = reach
        drawing.start(pageIndex, Rect(Offset.Zero, pageSize), point)
    }

    fun startResize(cover: Cover, corner: Int, pageSize: Size, point: Offset) {
        resize = Resize(cover, corner, Rect(Offset.Zero, pageSize), point)
    }

    fun dragTo(point: Offset) {
        val r = resize ?: return drawing.dragTo(point)
        val shown = resizedCover(r.cover, r.corner, point - r.start, r.page)
        selecting.selection.value = selecting.selectionWith(emptyList(), listOf(shown)).copy(reshapedCover = shown)
    }

    fun penUp(upPoint: Offset, moved: Boolean, cancelled: Boolean) {
        resize?.let { r ->
            resize = null
            return resized(r.cover, r.page.size, selecting.selection.value?.reshapedCover?.takeIf { moved && !cancelled })
        }
        val dragging = drawing.draft.value != null
        val (start, dragged) = drawing.end(upPoint) ?: return
        // A lost lift says it moved even when the pen never left the tap slop.
        if (cancelled || (moved && !dragging)) return
        if (!moved) return tap(start.pageIndex, start.from)
        val rect = withMinSide(dragged, start.page)
        val colour = sampling.lastColour ?: _covers.value.lastOrNull()?.colour ?: PAPER_WHITE
        val cover = Cover(newId(), start.pageIndex, rect.left, rect.top, rect.right, rect.bottom, colour)
        placedHere += cover.id
        val erased = erasedBy(start.pageIndex, rect)
        val gone = erased.mapTo(HashSet()) { it.id }
        symbols.update { list -> list.filter { it.id !in gone } }
        swap(emptyList(), listOf(cover))
        selecting.selection.value = selecting.selectionWith(emptyList(), listOf(cover))
        sampling.sample(listOf(cover), start.page.size, { PAPER_WHITE }) { sampled ->
            record(erased, emptyList(), emptyList(), sampled)
        }
    }

    fun moved(before: List<Symbol>, after: List<Symbol>, beforeCovers: List<Cover>, afterCovers: List<Cover>, page: Size, group: UndoStack.Group? = null) {
        val movedIds = before.mapTo(HashSet()) { it.id }
        symbols.update { list -> (list.filter { it.id !in movedIds } + after).sortedBy { it.id } }
        swap(beforeCovers, afterCovers)
        selecting.selection.value = selecting.selectionWith(after, afterCovers)
        waitingSymbols = movedIds
        sampling.sample(afterCovers, page, { it.colour }) { sampled ->
            waitingSymbols = emptySet()
            if (group == null) record(before, after, beforeCovers, sampled) else group.finish { record(before, after, beforeCovers, sampled) }
        }
    }

    fun pasted(pastedSymbols: List<Symbol>, pastedCovers: List<Cover>, page: Size, wrap: (Command) -> Command) {
        placedHere += pastedCovers.map { it.id }
        symbols.update { list -> (list + pastedSymbols).sortedBy { it.id } }
        swap(emptyList(), pastedCovers)
        selecting.selection.value = selecting.selectionWith(pastedSymbols, pastedCovers)
        waitingSymbols = pastedSymbols.mapTo(HashSet()) { it.id }
        sampling.sample(pastedCovers, page, { it.colour }) { sampled ->
            waitingSymbols = emptySet()
            record(emptyList(), pastedSymbols, emptyList(), sampled, wrap)
        }
    }

    private fun resized(cover: Cover, page: Size, after: Cover?) {
        val changed = after?.takeIf { it != cover }
        selecting.selection.value = selecting.selectionWith(emptyList(), listOf(changed ?: cover))
        if (changed == null) return
        swap(listOf(cover), listOf(changed))
        sampling.sample(listOf(changed), page, { it.colour }) { sampled ->
            record(emptyList(), emptyList(), listOf(cover), sampled)
        }
    }

    private class Resize(val cover: Cover, val corner: Int, val page: Rect, val start: Offset)

    private fun erasedBy(pageIndex: Int, rect: Rect): List<Symbol> =
        symbols.value.filter { it.pageIndex == pageIndex && symbolTouchesRect(drawn(it), rect, space) }

    fun drop() {
        drawing.drop()
        resize = null
    }

    fun swap(out: List<Cover>, into: List<Cover>) {
        val gone = (out + into).mapTo(HashSet()) { it.id }
        _covers.update { list -> (list.filter { it.id !in gone } + into).sortedBy { it.id } }
    }

    private fun tap(pageIndex: Int, point: Offset) {
        val onSymbol = selecting.symbolAt(pageIndex, point, tapReach, skip = emptySet(), group = null) != null
        val selected = selecting.selection.value?.coverIds.orEmpty()
        val hit = if (onSymbol) null else coverAt(_covers.value.filter { it.id !in selected }, pageIndex, point, tapReach)
        selecting.selection.value = hit?.let { selecting.selectionWith(emptyList(), listOf(it)) }
    }

    private fun record(
        before: List<Symbol>,
        after: List<Symbol>,
        beforeCovers: List<Cover>,
        sampled: List<Cover>,
        wrap: (Command) -> Command = { it },
    ) {
        val shown = selecting.selection.value
        val stillSelected = shown != null &&
            shown.coverIds == sampled.mapTo(HashSet()) { it.id } &&
            shown.ids == after.mapTo(HashSet()) { it.id }
        history.perform(wrap(step(before, after, beforeCovers, sampled)))
        selecting.selection.value = if (stillSelected) selecting.selectionWith(after, sampled) else shown
    }
}
