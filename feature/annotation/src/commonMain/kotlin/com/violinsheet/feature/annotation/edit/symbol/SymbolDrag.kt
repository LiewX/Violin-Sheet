package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.StrokeTransform
import com.violinsheet.core.ink.move
import com.violinsheet.core.ink.resize
import com.violinsheet.feature.annotation.edit.cover.rect
import kotlin.math.abs

/**
 * The drag of selected Symbols: a move, a resize from a corner of the frame (one Symbol only), or a selected slur's or
 * hairpin's handle dot (a reshape). It only computes the transform, or the reshaped Symbol, for the pen; SymbolEditing
 * shows it as the selection's preview (or reshaped) and saves it at the lift. Every drag starts from where the Symbols
 * are drawn ([drawn]: pushed inside their Page, #33), not from their stored place.
 */
internal class SymbolDrag(private val space: SymbolSpace, private val drawn: (Symbol) -> Symbol) {
    private var drag: Drag? = null
    private var reshape: Reshape? = null

    /** A drag is in progress: it is not in the history yet. */
    val active: Boolean get() = drag != null || reshape != null

    val box: Rect? get() = drag?.box

    /**
     * A drag of [symbol]'s [handle] dot on [page] from [start]: a slur's (#16 Q3, Q17, Q20) or a hairpin's end dot
     * (#17); not a transform, see [reshapeAt].
     */
    fun startReshape(symbol: Symbol, handle: SlurHandle, page: Rect, start: Offset) {
        drag = null
        val from = drawn(symbol)
        reshape = Reshape(symbol, from, handle, endShapeOf(from, space(from.pageIndex)).dot(handle), page, start)
    }

    /** The slur or hairpin as the handle drag with the pen at [point] makes it; null when there is no handle drag. */
    fun reshapeAt(point: Offset): Symbol? {
        val r = reshape ?: return null
        // An end dot moves by the pen's offset, so a pen down beside its middle doesn't make it jump; the direction dot
        // flips by where the pen is (#16 Q20).
        val target = if (r.handle == SlurHandle.Direction) point else r.dot + (point - r.start)
        return reshaped(r.from, r.handle, target, r.page, space(r.from.pageIndex))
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
        covers: List<Cover> = emptyList(),
    ) {
        reshape = null
        val from = symbols.map(drawn)
        val boxes = listOfNotNull(from.takeIf { it.isNotEmpty() }?.let { boxAround(it, space) }) + covers.map { it.rect }
        val box = boxes.reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }
        drag = Drag(symbols, from, covers, frame, frame.shown(frameMinSide, frameGap), frameGap, box, page, start, corner)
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
            // A pushed box sits on the edge give or take float error: a drag into that edge is no move (#33).
            null -> move(drag.box, drag.page, point - drag.start).translation.let {
                StrokeTransform(translation = Offset(beyondFloatError(it.x), beyondFloatError(it.y)))
            }
            else -> resize(drag.frame, drag.box, drag.page, corner, resizeTarget(drag.frame, drag.shown, drag.gap, corner, point - drag.start))
        }
    }

    /** The drag ends: the Symbols it held as they were at pen down, or null when there was no drag. */
    fun end(): Held? {
        val held = drag?.let { Held(it.symbols, it.from, it.covers, it.page) }
            ?: reshape?.let { Held(listOf(it.symbol), listOf(it.from), emptyList(), it.page) }
        cancel()
        return held
    }

    private fun beyondFloatError(d: Float) = if (abs(d) < FIT_TOLERANCE) 0f else d

    /** The Symbols a drag held at pen down: as [stored] (a step's before) and as [drawn] (what the transform moves). */
    internal class Held(val stored: List<Symbol>, val drawn: List<Symbol>, val covers: List<Cover>, val page: Rect)

    private class Reshape(val symbol: Symbol, val from: Symbol, val handle: SlurHandle, val dot: Offset, val page: Rect, val start: Offset)

    private class Drag(
        val symbols: List<Symbol>,
        val from: List<Symbol>,
        val covers: List<Cover>,
        val frame: SelectionFrame,
        val shown: SelectionFrame,
        val gap: Float,
        val box: Rect,
        val page: Rect,
        val start: Offset,
        val corner: Int?,
    )
}
