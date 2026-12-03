package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.feature.annotation.edit.cover.coverAt
import com.violinsheet.feature.annotation.edit.cover.coversInLoop
import com.violinsheet.feature.annotation.edit.cover.rect
import com.violinsheet.feature.annotation.edit.symbol.SymbolGroup
import com.violinsheet.feature.annotation.edit.symbol.boxAround
import com.violinsheet.feature.annotation.edit.symbol.SymbolKind
import com.violinsheet.feature.annotation.edit.symbol.SymbolSpace
import com.violinsheet.feature.annotation.edit.symbol.drawnOn
import com.violinsheet.feature.annotation.edit.symbol.endsOf
import com.violinsheet.feature.annotation.edit.symbol.frameAround
import com.violinsheet.feature.annotation.edit.symbol.selectionOf
import com.violinsheet.feature.annotation.edit.symbol.symbolsInLoop
import com.violinsheet.feature.annotation.edit.symbol.tapTouches
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

internal class EditSelecting(
    private val symbols: StateFlow<List<Symbol>>,
    private val mode: StateFlow<Mode>,
    private val editTools: StateFlow<EditTools>,
    /** Each Page's Symbol scale (read at each use, so a change shows at the next box). */
    private val space: SymbolSpace,
    private val covers: () -> List<Cover>,
) {
    val selection = MutableStateFlow<EditSelection?>(null)

    var visiblePages = emptyMap<Int, Size>()

    fun loopDone(pageIndex: Int, loop: List<Offset>) {
        if (mode.value != Mode.Edit) return
        val caught = symbolsInLoop(symbols.value.map(::drawn), pageIndex, loop, space)
        val caughtCovers = coversInLoop(covers(), pageIndex, loop)
        selection.value = if (caught.isEmpty() && caughtCovers.isEmpty()) null else selectionWith(caught, caughtCovers)
    }

    fun loopTapped(pageIndex: Int, point: Offset, reach: Float) {
        if (mode.value != Mode.Edit) return
        val hit = coverAt(covers(), pageIndex, point, reach) ?: return
        selection.value = selectionWith(emptyList(), listOf(hit))
    }

    fun refreshSelection() {
        val coverIds = selection.value?.coverIds.orEmpty()
        val selectedCovers = covers().filter { it.id in coverIds }
        if (selectedCovers.isNotEmpty()) return selection.update { it?.let { selectionWith(selectedSymbols(), selectedCovers) } }
        val selected = selectedSymbols().map(::drawn)
        if (selected.isNotEmpty()) selection.update { it?.copy(frame = frameAround(selected, space), ends = endsOf(selected, space)) }
    }

    /**
     * After an undo step: [symbols] are selected again (none clears the selection) only in Edit mode, when they are all
     * on one Page on screen (Decision 5, the lasso's rule; 7a.5). With the Symbol tool they must also all be of the
     * chosen group (#34).
     */
    fun reselect(symbols: List<Symbol>, covers: List<Cover> = emptyList()) {
        val tools = editTools.value
        val shows = mode.value == Mode.Edit && when (tools.chosen) {
            EditTool.Lasso -> true
            EditTool.Symbol -> covers.isEmpty() && allOf(tools.group, symbols)
            EditTool.Cover -> symbols.isEmpty()
            EditTool.Eraser -> false
        }
        val pages = symbols.map { it.pageIndex } + covers.map { it.pageIndex }
        val page = pages.firstOrNull()
        val onePage = page != null && page in visiblePages && pages.all { it == page }
        selection.value = if (shows && onePage) selectionWith(symbols, covers) else null
    }

    fun selectionWith(symbols: List<Symbol>, covers: List<Cover>): EditSelection {
        val shown = symbols.map(::drawn)
        if (covers.isEmpty()) return selectionOf(shown, space)
        val box = (covers.map { it.rect } + listOfNotNull(shown.takeIf { it.isNotEmpty() }?.let { boxAround(it, space) })).reduce { a, b ->
            Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
        }
        return EditSelection(
            covers.first().pageIndex, shown.mapTo(LinkedHashSet()) { it.id }, SelectionFrame(box.center, box.size / 2f, 0f), null,
            resizable = shown.isEmpty() && covers.size == 1, coverIds = covers.mapTo(LinkedHashSet()) { it.id },
        )
    }

    fun selectedSymbols(): List<Symbol> {
        val ids = selection.value?.ids ?: return emptyList()
        return symbols.value.filter { it.id in ids }
    }

    /** Where [s] is drawn, hit and dragged from: pushed inside its Page (#33); stored when its Page is off screen. */
    fun drawn(s: Symbol): Symbol =
        visiblePages[s.pageIndex]?.let { drawnOn(s, it, space) } ?: s

    fun select(symbol: Symbol): EditSelection = selectionOf(listOf(drawn(symbol)), space).also { selection.value = it }

    /**
     * The topmost (highest id) Symbol on Page [pageIndex], not in [skip], of [group] (null: any group), that a tap at
     * [point] with [reach] catches (a hairpin's wedge too, #17).
     */
    fun symbolAt(pageIndex: Int, point: Offset, reach: Float, skip: Set<Long>, group: SymbolGroup?): Symbol? =
        symbols.value.lastOrNull {
            it.pageIndex == pageIndex && it.id !in skip && (group == null || groupOf(it) == group) && tapTouches(drawn(it), point, reach, space)
        }

    fun keepsAfterKindChange(group: SymbolGroup): Boolean =
        !(editTools.value.chosen == EditTool.Symbol && !allOf(group, selectedSymbols()))

    private fun groupOf(symbol: Symbol): SymbolGroup? = SymbolKind.fromStored(symbol.kind)?.group

    private fun allOf(group: SymbolGroup, symbols: List<Symbol>): Boolean = symbols.all { groupOf(it) == group }
}
