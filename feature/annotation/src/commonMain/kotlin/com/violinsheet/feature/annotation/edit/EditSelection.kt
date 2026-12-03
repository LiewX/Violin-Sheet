package com.violinsheet.feature.annotation.edit

import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.StrokeTransform
import com.violinsheet.feature.annotation.edit.symbol.SelectedEnds

/**
 * The selected Symbols [ids], all on Page [pageIndex]: their [frame] (the union of their glyph boxes, unturned) and,
 * during a move or resize, the [preview] transform not yet baked in.
 */
data class EditSelection(
    val pageIndex: Int,
    val ids: Set<Long>,
    val frame: SelectionFrame,
    val preview: StrokeTransform?,
    /** It can be resized from a corner, and corner handles are drawn: one glyph Symbol (a slur has none, #16 Q5). */
    val resizable: Boolean = ids.size == 1,
    /**
     * One slur or hairpin selected alone, as shown: its handle dots (a slur's three, a hairpin's two ends) and its line
     * catch the pen (#16 Q2, Q3; #17).
     */
    val ends: SelectedEnds? = null,
    /** During a handle drag: the slur or hairpin as it will be after the lift, drawn in place of the stored one. */
    val reshaped: Symbol? = null,
    val coverIds: Set<Long> = emptySet(),
    val reshapedCover: Cover? = null,
) {
    val single: Boolean get() = ids.size == 1
}
