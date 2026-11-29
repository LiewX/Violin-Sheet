package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import kotlin.math.abs
import kotlin.math.sign

/**
 * A selected slur's three handle dots (#16 Q3, Q16): its ends and the direction dot, which only flips it. The order is
 * the corner index the pen layer sends for each.
 */
enum class SlurHandle { Start, End, Direction }

/** How far (staff spaces) across the chord the pen must go from the slur's side before a direction drag flips it (Q20). */
private const val FLIP_DISTANCE = 1f

/**
 * Where [handle]'s dot is on this slur. The direction dot sits outside the arch, away from the notes (#16 Q14): off the
 * apex by half the middle thickness plus [outside] Page points (the drawn dot's radius and a gap, on screen).
 */
internal fun SlurShape.dot(handle: SlurHandle, outside: Float = 0f): Offset = when (handle) {
    SlurHandle.Start -> start
    SlurHandle.End -> end
    SlurHandle.Direction -> apex + normal * (direction * (midThickness / 2 + outside))
}

/**
 * [slur] with its [handle] dot dragged to [target] (Page points) on [page], at [space] Page points per staff space (its
 * Page's Symbol scale). An end moves sideways only (#16 Q17): its x follows the pen, clamped to the Page and kept
 * [MIN_SLUR_LENGTH] from the other end, and it keeps its stored y. The direction dot ([target] the pen itself) flips
 * the slur when the pen is more than [FLIP_DISTANCE] staff space across the chord on the other side; otherwise [slur]
 * is returned as it is, so nothing is written (Q20). The arch height is never set: it follows the length.
 */
internal fun reshaped(slur: Symbol, handle: SlurHandle, target: Offset, page: Rect, space: Float): Symbol {
    val shape = SlurShape.of(slur, space)
    return when (handle) {
        SlurHandle.Start -> slur.copy(x = endAt(target.x, shape.end.x, shape.start.x, page))
        SlurHandle.End -> slur.copy(endX = endAt(target.x, shape.start.x, shape.end.x, page))
        SlurHandle.Direction -> if (flips(shape, target)) slur.copy(bend = -shape.direction) else slur
    }
}

/** Whether the pen at [target] is more than [FLIP_DISTANCE] staff space across [shape]'s chord from its side. */
private fun flips(shape: SlurShape, target: Offset): Boolean {
    val mid = (shape.start + shape.end) / 2f
    val signed = (target.x - mid.x) * shape.normal.x + (target.y - mid.y) * shape.normal.y
    return -shape.direction * signed > FLIP_DISTANCE * shape.space
}

/** The dragged end's x at [target] on [page], at least [MIN_SLUR_LENGTH] from the [other] end's x; [was] where it was. */
private fun endAt(target: Float, other: Float, was: Float, page: Rect): Float {
    val x = target.coerceIn(page.left, page.right)
    if (abs(x - other) >= MIN_SLUR_LENGTH) return x
    // Onto the other end: pushed out on the pen's side of it (where it was, when right on it), else the other side.
    val side = sign(x - other).takeIf { it != 0f } ?: sign(was - other).takeIf { it != 0f } ?: 1f
    val pushed = (other + side * MIN_SLUR_LENGTH).coerceIn(page.left, page.right)
    return if (abs(pushed - other) >= MIN_SLUR_LENGTH) pushed else (other - side * MIN_SLUR_LENGTH).coerceIn(page.left, page.right)
}
