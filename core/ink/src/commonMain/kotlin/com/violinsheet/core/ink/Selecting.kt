package com.violinsheet.core.ink

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil

// The lasso: which strokes it or a tap catches (Page points), and what a pen touch on the selection's frame hits
// (screen px).
// The frame and its actions are in SelectionFrame.kt.

// A pen-down that stays within this of where it started is a tap; the Lasso picks a stroke whose ink is this near.
val TAP_SLOP = 8.dp
val INK_TAP_REACH = 4.dp

/** Each segment is measured in pieces no longer than this, so a lasso edge crossing a long segment counts its part. */
private const val LASSO_PIECE = 1f

/**
 * The ids (in list order) of the strokes on Page [pageIndex] the [lasso] catches: those wholly inside it (as in Samsung
 * Notes), or with [includePartlyEnclosed] those with more than half their length inside. Length, not points: slow pen
 * movement crowds points. The lasso is closed from its last point to its first, and inside follows the nonzero winding
 * rule, so both loops of a figure eight count.
 */
fun lassoSelects(strokes: List<InkStroke>, pageIndex: Int, lasso: List<Offset>, includePartlyEnclosed: Boolean): List<Long> {
    if (lasso.size < 3) return emptyList()
    val lassoBox = boundsOf(lasso)
    return strokes.filter {
        it.pageIndex == pageIndex && it.pointBounds().meets(lassoBox) &&
            caughtBy(it.points.size, { i -> Offset(it.points[i].x, it.points[i].y) }, lasso, includePartlyEnclosed)
    }.map { it.id }
}

/**
 * Whether [rect] (Page points) is wholly inside [lasso]: its outline is measured as a stroke's path is by
 * [lassoSelects], so concave loops and both lobes of a figure eight behave as for Ink. A Symbol's glyph box, and a
 * Cover's rect (#18). Fewer than 3 lasso points hold nothing.
 */
fun rectInsideLasso(rect: Rect, lasso: List<Offset>): Boolean {
    if (lasso.size < 3 || !rect.meets(boundsOf(lasso))) return false
    val outline = listOf(rect.topLeft, rect.topRight, rect.bottomRight, rect.bottomLeft, rect.topLeft)
    return caughtBy(outline.size, outline::get, lasso, includePartlyEnclosed = false)
}

/**
 * Whether the open path [points] (Page points) is wholly inside [lasso], measured as [lassoSelects] measures a stroke:
 * a slur Symbol's drawn edges (#16). Fewer than 3 lasso points, or no points, hold nothing.
 */
fun pathInsideLasso(points: List<Offset>, lasso: List<Offset>): Boolean {
    if (lasso.size < 3 || points.isEmpty() || !boundsOf(points).meets(boundsOf(lasso))) return false
    return caughtBy(points.size, points::get, lasso, includePartlyEnclosed = false)
}

/** Whether the path of [count] points ([pointAt]) is caught by [lasso], as [lassoSelects] says. */
private inline fun caughtBy(count: Int, pointAt: (Int) -> Offset, lasso: List<Offset>, includePartlyEnclosed: Boolean): Boolean {
    var total = 0f
    var inside = 0f
    for (i in 1 until count) {
        val a = pointAt(i - 1)
        val b = pointAt(i)
        val length = (b - a).getDistance()
        if (length == 0f) continue
        val pieces = ceil(length / LASSO_PIECE).toInt()
        val piece = length / pieces
        for (k in 0 until pieces) {
            val t = (k + 0.5f) / pieces
            if (windingNumber(Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t), lasso) != 0) {
                inside += piece
            } else if (!includePartlyEnclosed) {
                return false // wholly inside or not at all
            }
        }
        total += length
    }
    // A dot (or a stroke that never moved) is inside if its point is.
    if (total == 0f) return windingNumber(pointAt(0), lasso) != 0
    return !includePartlyEnclosed || inside > total / 2
}

fun strokesAt(strokes: List<InkStroke>, pageIndex: Int, at: Offset, slop: Float): List<Long> =
    strokes.filter { it.pageIndex == pageIndex && mayReach(it.pointBounds(), it.size, at, slop) && it.touchedBy(at, slop) }
        .map { it.id }.asReversed()

fun beyondSlop(down: Offset, now: Offset, slopPx: Float): Boolean = (now - down).getDistanceSquared() > slopPx * slopPx

/** How many times [polygon] (closed from its last point to its first) winds around [p]; 0 means outside. */
private fun windingNumber(p: Offset, polygon: List<Offset>): Int {
    var winding = 0
    for (i in polygon.indices) {
        val a = polygon[i]
        val b = polygon[(i + 1) % polygon.size]
        // Which side of a→b the point is on: positive is left.
        val side = (b.x - a.x) * (p.y - a.y) - (p.x - a.x) * (b.y - a.y)
        if (a.y <= p.y) {
            if (b.y > p.y && side > 0) winding++
        } else if (b.y <= p.y && side < 0) {
            winding--
        }
    }
    return winding
}

/** What a pen touch on a selection's frame hits. */
sealed interface FrameHit {
    data object RotateHandle : FrameHit

    /** A resize handle; [index] as in SelectionFrame.corners. */
    data class Corner(val index: Int) : FrameHit

    data object Inside : FrameHit

    data object Outside : FrameHit
}

/** Where the rotate handle is on screen: [distancePx] beyond the middle of the frame's top edge, along its angle. */
fun rotateHandle(frame: SelectionFrame, placement: PagePlacement, distancePx: Float): Offset {
    val topMiddle = placement.toScreen(frame.toPage(Offset(0f, -frame.halfSize.height)))
    return topMiddle + Offset(0f, -distancePx).rotated(frame.angleDegrees)
}

/**
 * What [screenPoint] hits on [frame] as shown at [placement] (SelectionFrame.shownAt, each side at least [minSidePx]):
 * the rotate handle first (rotateHandle), then a corner, both within [handleRadiusPx]; then the inside, the frame
 * widened by [insideMarginPx]; else outside. With [rotatable] false (a Symbol's frame) there is no rotate handle, so
 * [FrameHit.RotateHandle] never comes back.
 */
fun hitTest(
    frame: SelectionFrame,
    placement: PagePlacement,
    screenPoint: Offset,
    handleRadiusPx: Float,
    rotateHandleDistancePx: Float,
    insideMarginPx: Float,
    minSidePx: Float,
    rotatable: Boolean = true,
    gapPx: Float = 0f,
): FrameHit {
    val shown = frame.shownAt(placement, minSidePx, gapPx)
    val reach = handleRadiusPx * handleRadiusPx
    if (rotatable && (rotateHandle(shown, placement, rotateHandleDistancePx) - screenPoint).getDistanceSquared() <= reach) {
        return FrameHit.RotateHandle
    }
    shown.corners().forEachIndexed { i, corner ->
        if ((placement.toScreen(corner) - screenPoint).getDistanceSquared() <= reach) return FrameHit.Corner(i)
    }
    val local = shown.toLocal(placement.toPage(screenPoint))
    val margin = insideMarginPx / placement.scale
    val inside = abs(local.x) <= shown.halfSize.width + margin && abs(local.y) <= shown.halfSize.height + margin
    return if (inside) FrameHit.Inside else FrameHit.Outside
}

private fun boundsOf(points: List<Offset>) =
    Rect(points.minOf { it.x }, points.minOf { it.y }, points.maxOf { it.x }, points.maxOf { it.y })

/** Like Rect.overlaps, but a box with no width or height (a dot, a straight line) still counts when it touches. */
private fun Rect.meets(other: Rect) = left <= other.right && other.left <= right && top <= other.bottom && other.top <= bottom
