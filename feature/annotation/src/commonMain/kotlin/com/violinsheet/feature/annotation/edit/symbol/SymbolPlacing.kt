package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.max

/** The stored bend of a slur placed arching above (#16: the bend holds the direction only). */
private const val ABOVE = 1f

/**
 * A slur's or hairpin's first tap (#16, #17): its start [point] on Page [pageIndex], shown as a dot in [colour] until
 * the next pen down on that Page ends it. Not saved, not in the history.
 */
internal data class PendingStart(val pageIndex: Int, val point: Offset, val kind: SymbolKind, val colour: Int)

/**
 * A Symbol being placed (pen down on empty Page with the Symbol tool): the chosen kind shows under the pen, follows it,
 * and at the lift [place] is called with it. Not in SymbolEditing's list, not saved, not in the history until then.
 * A slur or hairpin is placed by a drag, or by two taps: the first leaves a [pending] start, the second places it.
 */
internal class SymbolPlacing(private val space: SymbolSpace, private val place: (Symbol) -> Unit) {
    private val _symbol = MutableStateFlow<Symbol?>(null)

    /** The Symbol under the pen while it is being placed: drawn on top. */
    val symbol: StateFlow<Symbol?> = _symbol.asStateFlow()

    private val _pending = MutableStateFlow<PendingStart?>(null)

    /** A slur's or hairpin's start after its first tap, waiting for the second (#16 Q9: only a dot shows, no hover preview). */
    val pending: StateFlow<PendingStart?> = _pending.asStateFlow()

    private var at: Placement? = null

    /** A placement is in progress (a pending start alone is not one). */
    val active: Boolean get() = at != null

    /**
     * Pen down on empty Page [pageIndex] (bounds [page]): [symbol], of [kind], shows at [point] at once (#27). [reach]
     * (Page points) is the tap slop: a slur's or hairpin's end that close to its start is a tap.
     */
    fun start(symbol: Symbol, kind: SymbolKind, pageIndex: Int, page: Rect, point: Offset, reach: Float) {
        begin(Placement(kind, page, pageIndex, reach, ending = false, origin = point), symbol, point)
    }

    /**
     * Pen down at [point] on the pending start's Page (bounds [page]), whatever is under it (#16 Q4): the slur or
     * hairpin, with the id [id], in [colour] (current at this second tap, Q11), shows from the start to the pen and is placed at the lift.
     */
    fun startEnd(id: Long, colour: Int, page: Rect, point: Offset, reach: Float) {
        val pending = _pending.value ?: return
        val symbol = Symbol(id, pending.pageIndex, pending.kind.stored, pending.point.x, pending.point.y, 1f, colour)
        begin(Placement(pending.kind, page, pending.pageIndex, reach, ending = true, origin = pending.point), symbol, point)
    }

    private fun begin(placement: Placement, symbol: Symbol, point: Offset) {
        at = placement
        _symbol.value = symbol
        show(placement, point)
    }

    /** The pen is at [point]: the placement follows it. */
    fun dragTo(point: Offset) {
        show(at ?: return, point)
    }

    /**
     * A glyph centred on [point]; a slur or hairpin from its start (the down point, or the pending start) to [point]'s x
     * clamped to the start Page, at the start's height (always horizontal, #16 Q17); a slur arching above, a hairpin at
     * least [MIN_HAIRPIN_LENGTH] long once beyond the tap slop ([hairpinEnd]). Each is then pushed so its whole box, a
     * slur's arch or a hairpin's opening included, is inside its start Page (design 7a.3: it never moves to another Page;
     * #33). A slur or hairpin is built from its [Placement.origin] each time, so the push never drifts across pen moves.
     */
    private fun show(placement: Placement, point: Offset) {
        val shown = _symbol.value ?: return
        val page = placement.page
        val o = placement.origin
        val penX = point.x.coerceIn(page.left, page.right)
        val unpushed = when (placement.kind.shape) {
            SymbolShape.Glyph -> shown.copy(x = point.x, y = point.y)
            SymbolShape.Slur -> shown.copy(x = o.x, y = o.y, endX = penX, endY = o.y, bend = ABOVE)
            SymbolShape.Hairpin -> {
                val endX = hairpinEnd(o.x, penX, placement.reach, space(placement.pageIndex))
                shown.copy(x = o.x, y = o.y, endX = endX, endY = o.y, bend = null)
            }
        }
        _symbol.value = pushedInside(unpushed, page, space(placement.pageIndex))
    }

    /** The placement in progress ends: nothing is placed, saved or undoable. A pending start stays ([dropPending]). */
    fun drop() {
        at = null
        _symbol.value = null
    }

    /** The pending start goes (a tool, kind or mode switch, undo, its Page off screen, a pen down on another Page). */
    fun dropPending() {
        _pending.value = null
    }

    /** A colour [argb] was picked between the two taps: the start dot shows it (the slur takes it at the second tap). */
    fun recolourPending(argb: Int) {
        _pending.value = _pending.value?.copy(colour = argb)
    }

    /**
     * The pen lifted, after a drag beyond the tap slop ([moved]) or not: the placement ends, and unless [cancelled] the
     * Symbol is placed as its kind's shape means. A cancelled second tap keeps the pending start.
     */
    fun lift(cancelled: Boolean, moved: Boolean) {
        val placement = at ?: return
        val symbol = _symbol.value
        drop()
        if (cancelled || symbol == null) return
        // The kind chosen at pen down decides what the gesture from empty Page means.
        when (placement.kind.shape) {
            // One glyph: placed where it was shown, after a tap or a drag (a lost lift too: the last shown position).
            SymbolShape.Glyph -> place(symbol)
            // A slur or hairpin: by a drag, or by two taps.
            SymbolShape.Slur, SymbolShape.Hairpin -> {
                // Along x: the end is at the start's height (Q17), so the pen's y never makes a length.
                val length = abs((symbol.endX ?: symbol.x) - symbol.x)
                val sameSpot = length <= max(placement.reach, MIN_SLUR_LENGTH)
                when {
                    // The second tap or drag places start → end; on the start's own spot it places nothing and the
                    // start stays (a double tap).
                    placement.ending -> if (!sameSpot) {
                        _pending.value = null
                        place(symbol)
                    }
                    // A tap, a drag back to its start, or a lost lift that never left the slop (Q8): the first of two
                    // taps, never a zero-length slur. The start is where the pen tapped, not the pushed start (#33).
                    !moved || sameSpot -> _pending.value = PendingStart(placement.pageIndex, placement.origin, placement.kind, symbol.colour)
                    // A drag places from the down point to where it was last shown (a lost lift too).
                    else -> place(symbol)
                }
            }
        }
    }

    /**
     * A placement in progress: the [kind] chosen at pen down, on the start Page [pageIndex] with bounds [page], [reach]
     * the tap slop in Page points; [ending] for a two-tap kind's second tap; [origin] its start (the down point, or the
     * pending start) before any push.
     */
    private class Placement(
        val kind: SymbolKind,
        val page: Rect,
        val pageIndex: Int,
        val reach: Float,
        val ending: Boolean,
        val origin: Offset,
    )
}
