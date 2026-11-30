package com.violinsheet.feature.annotation

import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.SelectionFrame
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Swaps the strokes [out] for [into] on the Ink layer: drawing a stroke swaps nothing for it, an erase swaps the
 * strokes it touched for the pieces it left. Undo swaps back, each stroke at its place, so overlap order is kept.
 * [write] saves a change; [reselect] selects strokes again (a lasso delete's undo).
 */
internal class SwapStrokes(
    private val strokes: MutableStateFlow<List<InkStroke>>,
    private val write: (removeIds: Set<Long>, add: List<InkStroke>) -> Unit,
    private val reselect: (pageIndex: Int, ids: List<Long>, frame: SelectionFrame) -> Unit,
    private val out: List<InkStroke>,
    private val into: List<InkStroke>,
    /** Where [out] were before they were taken out; given for an erase, which was applied as it happened. */
    private var outPlaces: Places<InkStroke>? = null,
    /** A lasso delete: undoing it selects [out] again, in this frame (which keeps the angle a rotate gave it). */
    private val selectOnRevert: SelectionFrame? = null,
) : Command {
    private val outIds = out.mapTo(HashSet()) { it.id }
    private val intoIds = into.mapTo(HashSet()) { it.id }
    private var intoPlaces: Places<InkStroke>? = null

    override fun apply() {
        val (without, places) = strokes.value.takeOut { it.id in outIds }
        outPlaces = places
        strokes.value = intoPlaces?.let { without.putBack(it) } ?: (without + into)
        save(outIds, into)
    }

    override fun revert() {
        revertOnScreen()
        save(intoIds, out)
        selectOnRevert?.let { reselect(out.first().pageIndex, out.map { it.id }, it) }
    }

    /** Swaps back in memory only: for an erase cancelled before anything of it was saved. */
    fun revertOnScreen() {
        val (without, places) = strokes.value.takeOut { it.id in intoIds }
        intoPlaces = places
        strokes.value = without.putBack(checkNotNull(outPlaces) { "reverted before applied" })
    }

    fun save(removeIds: Set<Long>, add: List<InkStroke>) = write(removeIds, add)
}
