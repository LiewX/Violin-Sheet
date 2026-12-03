package com.violinsheet.feature.annotation

import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.SelectionFrame
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Swaps the strokes [out] for [into] on the Ink layer: drawing a stroke swaps nothing for it, an erase swaps the
 * strokes it touched for the pieces it left. Undo swaps back, each stroke at its place, so overlap order is kept.
 */
internal class SwapStrokes(
    private val strokes: MutableStateFlow<List<InkStroke>>,
    private val write: (removeIds: Set<Long>, add: List<InkStroke>) -> Unit,
    private val reselect: (pageIndex: Int, ids: List<Long>, frame: SelectionFrame) -> Unit,
    private val out: List<InkStroke>,
    private val into: List<InkStroke>,
    /** Where [out] were before they were taken out; given for an erase, which was applied as it happened. */
    private var outPlaces: Places<InkStroke>? = null,
    private val frameOnRevert: SelectionFrame? = null,
) : Command {
    private val outIds = out.mapTo(HashSet()) { it.id }
    private val intoIds = into.mapTo(HashSet()) { it.id }
    private var intoPlaces: Places<InkStroke>? = null

    override fun apply() {
        val (without, places) = strokes.value.takeOut { it.id in outIds }
        outPlaces = places
        val redone = intoPlaces != null
        strokes.value = intoPlaces?.let { without.putBack(it) } ?: (without + into)
        save(outIds, into)
        if (redone) selectBack(into, null)
    }

    override fun revert() {
        revertOnScreen()
        save(intoIds, out)
        selectBack(out, frameOnRevert)
    }

    private fun selectBack(back: List<InkStroke>, frame: SelectionFrame?) {
        val page = back.mapTo(HashSet()) { it.pageIndex }.singleOrNull() ?: return
        reselect(page, back.map { it.id }, frame ?: SelectionFrame.around(back))
    }

    /** Swaps back in memory only: for an erase cancelled before anything of it was saved. */
    fun revertOnScreen() {
        val (without, places) = strokes.value.takeOut { it.id in intoIds }
        intoPlaces = places
        strokes.value = without.putBack(checkNotNull(outPlaces) { "reverted before applied" })
    }

    fun save(removeIds: Set<Long>, add: List<InkStroke>) = write(removeIds, add)
}
