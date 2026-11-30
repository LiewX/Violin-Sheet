package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import kotlin.math.abs
import kotlin.math.sign

/**
 * A selected slur's three handle dots (#16 Q3, Q16): its ends and the direction dot, which only flips it. The order is
 * the corner index the pen layer sends for each. A selected hairpin uses [Start] and [End] only (#17); the name stays
 * until a cleanup renames it EndHandle.
 */
enum class SlurHandle { Start, End, Direction }

/** How far (staff spaces) across the chord the pen must go from the slur's side before a direction drag flips it (Q20). */
private const val FLIP_DISTANCE = 1f

/**
 * [symbol], a slur or a hairpin, with its [handle] dot dragged to [target] (Page points) on [page], at [space] Page
 * points per staff space (its Page's Symbol scale); [symbol] is its drawn place (#33).
 */
internal fun reshaped(symbol: Symbol, handle: SlurHandle, target: Offset, page: Rect, space: Float): Symbol =
    if (SymbolKind.fromStored(symbol.kind)?.shape == SymbolShape.Hairpin) {
        reshapedHairpin(symbol, handle, target, page, space)
    } else {
        reshapedSlur(symbol, handle, target, page, space)
    }

/**
 * An end moves sideways only (#16 Q17): its x follows the pen, kept [MIN_SLUR_LENGTH] from the other end, and stops
 * once the slur's box, arch included, reaches the Page edge; it keeps its y. The direction dot ([target] the pen itself)
 * flips the slur when the pen is more than [FLIP_DISTANCE] staff space across the chord on the other side, pushed back
 * inside the Page; otherwise [slur] is returned as it is, so nothing is written (Q20). The arch height is never set: it
 * follows the length.
 */
private fun reshapedSlur(slur: Symbol, handle: SlurHandle, target: Offset, page: Rect, space: Float): Symbol {
    val shape = SlurShape.of(slur, space)
    val start = shape.start.x
    val end = shape.end.x
    val min = MIN_SLUR_LENGTH
    return when (handle) {
        SlurHandle.Start -> stopAtEdge(start, endAt(target.x, end, start, page, min), end, page, space, min) { slur.copy(x = it) }
        SlurHandle.End -> stopAtEdge(end, endAt(target.x, start, end, page, min), start, page, space, min) { slur.copy(endX = it) }
        SlurHandle.Direction ->
            if (flips(shape, target)) pushedInside(slur.copy(bend = -shape.direction), page, space) else slur
    }
}

/**
 * A hairpin's end moves sideways only, as a slur's, kept [MIN_HAIRPIN_LENGTH] staff spaces from the other end: within
 * that zone it sits at its edge on the pen's side, so it jumps over the zone as the pen passes the other end (#17).
 * Once it is on the other side of the other end, the kind is inverted (crescendo ↔ decrescendo), so the open end stays
 * with the dot that was open; a crossing the Page edge blocks goes back to its own side and never inverts. A hairpin has
 * no direction dot: [SlurHandle.Direction] returns it as it is.
 */
private fun reshapedHairpin(hairpin: Symbol, handle: SlurHandle, target: Offset, page: Rect, space: Float): Symbol {
    val shape = HairpinShape.of(hairpin, space)
    val min = MIN_HAIRPIN_LENGTH * shape.space
    val (was, other) = when (handle) {
        SlurHandle.Start -> shape.start.x to shape.end.x
        SlurHandle.End -> shape.end.x to shape.start.x
        SlurHandle.Direction -> return hairpin
    }
    val kind = SymbolKind.fromStored(hairpin.kind) ?: return hairpin
    fun moved(x: Float): Symbol {
        val stored = if (sign(x - other) != sign(was - other)) kind.inverted.stored else hairpin.kind
        return if (handle == SlurHandle.Start) hairpin.copy(x = x, kind = stored) else hairpin.copy(endX = x, kind = stored)
    }
    return stopAtEdge(was, endAt(target.x, other, was, page, min), other, page, space, min, ::moved)
}

/** Rounds of bisection in [stopAtEdge]: the stop lands within 2⁻²⁰ of the drag's length of the edge. */
private const val STOP_ROUNDS = 20

/**
 * The slur or hairpin [moved] to [wanted] (a dragged end's x), or, when its box would then cross [page]'s edge, moved
 * to the farthest x from [was] towards [wanted] whose box still fits (#33). When even [was] doesn't fit (a Symbol whose
 * box is bigger than its Page, which no push can fit), [wanted] is kept as it is. A stop that would leave the end under
 * [min] from the [other] end (a drag across it, towards an edge the far side can't reach) goes to [min] from it on
 * [was]'s side, as `endAt` does when the edge blocks.
 */
private fun stopAtEdge(
    was: Float,
    wanted: Float,
    other: Float,
    page: Rect,
    space: Float,
    min: Float,
    moved: (Float) -> Symbol,
): Symbol {
    fun fits(x: Float) = boxOf(moved(x), space).fitsIn(page)
    if (fits(wanted) || !fits(was)) return moved(wanted)
    // The stop itself is against the exact edge: the arch height barely changes with length (near 100 pt long, 0.7 pt
    // of length moves it 0.01 pt), so FIT_TOLERANCE there would let the end run on well past the edge.
    fun fitsExactly(x: Float) = boxOf(moved(x), space).fitsIn(page, tolerance = 0f)
    var fit = 0f
    var past = 1f
    repeat(STOP_ROUNDS) {
        val t = (fit + past) / 2
        if (fitsExactly(was + (wanted - was) * t)) fit = t else past = t
    }
    val x = was + (wanted - was) * fit
    if (abs(x - other) >= min) return moved(x)
    // Shorter than [was] on the same side, so it fits whenever [was] does.
    return moved(other + sign(was - other) * min)
}

/** Whether the pen at [target] is more than [FLIP_DISTANCE] staff space across [shape]'s chord from its side. */
private fun flips(shape: SlurShape, target: Offset): Boolean {
    val mid = (shape.start + shape.end) / 2f
    val signed = (target.x - mid.x) * shape.normal.x + (target.y - mid.y) * shape.normal.y
    return -shape.direction * signed > FLIP_DISTANCE * shape.space
}

/** The dragged end's x at [target] on [page], at least [min] from the [other] end's x; [was] where it was. */
private fun endAt(target: Float, other: Float, was: Float, page: Rect, min: Float): Float {
    val x = target.coerceIn(page.left, page.right)
    if (abs(x - other) >= min) return x
    // Onto the other end: pushed out on the pen's side of it (where it was, when right on it), else the other side.
    val side = sign(x - other).takeIf { it != 0f } ?: sign(was - other).takeIf { it != 0f } ?: 1f
    val pushed = (other + side * min).coerceIn(page.left, page.right)
    return if (abs(pushed - other) >= min) pushed else (other - side * min).coerceIn(page.left, page.right)
}
