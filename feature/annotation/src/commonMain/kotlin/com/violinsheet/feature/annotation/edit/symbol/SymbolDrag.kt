package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.StrokeTransform
import com.violinsheet.core.ink.move
import com.violinsheet.core.ink.resize

/**
 * The drag of selected Symbols: a move, a resize from a corner of the frame (one Symbol only), or a selected slur's
 * handle dot (a reshape). It only computes the transform, or the reshaped slur, for the pen; SymbolEditing shows it as
 * the selection's preview (or reshaped) and saves it at the lift.
 */
internal class SymbolDrag(private val space: SymbolSpace) {
    private var drag: Drag? = null
    private var reshape: Reshape? = null

    /** A drag is in progress: it is not in the history yet. */
    val active: Boolean get() = drag != null || reshape != null

    /** A drag of [slur]'s [handle] dot on [page] from [start] (#16 Q3, Q17, Q20); not a transform, see [reshapeAt]. */
    fun startReshape(slur: Symbol, handle: SlurHandle, page: Rect, start: Offset) {
        drag = null
        reshape = Reshape(slur, handle, SlurShape.of(slur, space(slur.pageIndex)).dot(handle), page, start)
    }

    /** The slur as the handle drag with the pen at [point] makes it; null when there is no handle drag. */
    fun reshapeAt(point: Offset): Symbol? {
        val r = reshape ?: return null
        // An end dot moves by the pen's offset, so a pen down beside its middle doesn't make it jump; the direction dot
        // flips by where the pen is (#16 Q20).
        val target = if (r.handle == SlurHandle.Direction) point else r.dot + (point - r.start)
        return reshaped(r.slur, r.handle, target, r.page, space(r.slur.pageIndex))
    }

    /**
     * A move of [symbols] ([corner] null) or a resize from [corner] of [frame] (one Symbol only), from [start]; [frame]
     * is shown at least [frameMinSide] a side, [frameGap] off the Symbols; their boxes' union limits a move, so it
     * stops them all as a group at the Page edge.
     */
    fun start(
        symbols: List<Symbol>,
        frame: SelectionFrame,
        page: Rect,
        start: Offset,
        corner: Int?,
        frameMinSide: Float = 0f,
        frameGap: Float = 0f,
    ) {
        reshape = null
        drag = Drag(symbols, frame, frame.shown(frameMinSide, frameGap), frameGap, boxAround(symbols, space), page, start, corner)
    }

    /** Forgets the drag with no step. */
    fun cancel() {
        drag = null
        reshape = null
    }

    /** The transform of the drag with the pen at [point]; null when there is no drag. */
    fun transformAt(point: Offset): StrokeTransform? {
        val drag = drag ?: return null
        return when (val corner = drag.corner) {
            null -> move(drag.box, drag.page, point - drag.start)
            else -> resize(drag.frame, drag.box, drag.page, corner, resizeTarget(drag.frame, drag.shown, drag.gap, corner, point - drag.start))
        }
    }

    /** The drag ends: the Symbols it held as they were at pen down, or null when there was no drag. */
    fun end(): List<Symbol>? {
        val held = drag?.symbols ?: reshape?.let { listOf(it.slur) }
        cancel()
        return held
    }

    private class Reshape(val slur: Symbol, val handle: SlurHandle, val dot: Offset, val page: Rect, val start: Offset)

    private class Drag(
        val symbols: List<Symbol>,
        val frame: SelectionFrame,
        val shown: SelectionFrame,
        val gap: Float,
        val box: Rect,
        val page: Rect,
        val start: Offset,
        val corner: Int?,
    )
}
