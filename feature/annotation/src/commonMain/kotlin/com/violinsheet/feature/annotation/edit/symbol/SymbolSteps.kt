package com.violinsheet.feature.annotation.edit.symbol

import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.feature.annotation.UndoStack
import com.violinsheet.feature.annotation.edit.EditSelecting
import com.violinsheet.feature.annotation.edit.cover.CoverEditing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class SymbolSteps(
    private val editing: SymbolEditing,
    private val history: UndoStack,
    private val symbols: MutableStateFlow<List<Symbol>>,
    private val selecting: EditSelecting,
    private val coverEditing: CoverEditing,
    private val placement: SymbolPlacing,
    private val save: (removeIds: List<Long>, add: List<Symbol>, removeCoverIds: List<Long>, addCovers: List<Cover>) -> Unit,
) {
    fun deleteSelection() {
        // A running sample's step would bring a deleted Cover back.
        if (coverEditing.sampleRunning) return
        val selected = selecting.selectedSymbols()
        val coverIds = selecting.selection.value?.coverIds.orEmpty()
        val covers = coverEditing.covers.value.filter { it.id in coverIds }
        editing.clearSelection()
        if (selected.isEmpty() && covers.isEmpty()) return
        history.perform(ReplaceSymbols(selected, emptyList(), editing, covers, emptyList()))
    }

    /**
     * The selected Symbols take the colour [argb], as one undo step; they stay selected. None changing (all already
     * [argb]) is no step. Not during a pen gesture: a drag holds the Symbols as they were at pen down. A slur's pending
     * start shows [argb] too (no selection exists while it waits).
     */
    fun recolourSelection(argb: Int) {
        if (editing.busy) return
        placement.recolourPending(argb)
        val selected = selecting.selectedSymbols()
        if (selected.none { it.colour != argb }) return
        val coverIds = selecting.selection.value?.coverIds.orEmpty()
        val covers = coverEditing.covers.value.filter { it.id in coverIds }
        history.perform(ReplaceSymbols(selected, selected.map { it.copy(colour = argb) }, editing, covers, covers))
    }

    /** Takes [out] out of the list and adds [into], keeping it sorted by id, and saves the change. */
    fun swap(out: List<Symbol>, into: List<Symbol>, outCovers: List<Cover> = emptyList(), intoCovers: List<Cover> = emptyList()) {
        val outIds = out.mapTo(HashSet()) { it.id }
        val gone = outIds + into.map { it.id }
        symbols.update { list -> (list.filter { it.id !in gone } + into).sortedBy { it.id } }
        coverEditing.swap(outCovers, intoCovers)
        save(outIds.toList(), into, outCovers.map { it.id }, intoCovers)
    }
}
