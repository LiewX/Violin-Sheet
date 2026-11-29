package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.HANDLE_DRAWN_RADIUS
import com.violinsheet.core.ink.HANDLE_HIT_RADIUS
import com.violinsheet.core.ink.INSIDE_MARGIN
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.hitTest

/** Whether the pen at [now] has gone further than [slopPx] from [down] (screen px): a drag, not a tap. */
internal fun beyondSlop(down: Offset, now: Offset, slopPx: Float): Boolean = (now - down).getDistanceSquared() > slopPx * slopPx

/**
 * The tool a pen gesture uses, decided once at pen down: the Eraser while the side button is held ([eraseHeld]), with
 * any tool, else the [chosen] one.
 */
internal fun editToolForGesture(chosen: EditTool, eraseHeld: Boolean): EditTool = if (eraseHeld) EditTool.Eraser else chosen

/** A screen distance [px] as Page points on [placement]. */
internal fun PagePlacement.pagePoints(px: Float): Float = px / scale

/** How far a selection's frame catches the pen: within [handleRadius] of a corner, and [insideMargin] outside the frame. */
internal data class FrameCatch(val handleRadius: Dp, val insideMargin: Dp)

/**
 * The catch area of a Symbol selection's frame with [tool]. The Symbol tool catches only on a drawn corner dot or inside
 * the drawn frame, so a tap right next to it places a new Symbol (#32); the Lasso keeps the wider reach of Ink's lasso.
 */
internal fun frameCatch(tool: EditTool): FrameCatch =
    if (tool == EditTool.Symbol) FrameCatch(HANDLE_DRAWN_RADIUS, 0.dp) else FrameCatch(HANDLE_HIT_RADIUS, INSIDE_MARGIN)

/** The gap, on screen, between the Symbols and their selection frame on every side (SPECS, Edit mode → Changing). */
internal val EDIT_FRAME_GAP = 6.dp

/**
 * The scale of the Symbols for a resize that scales the [shown] frame by [shownScale] about its anchor: the shown frame
 * minus the [gap] is what scales, so the gap stays the same (the larger side is what tracks the pen). With no gap it is
 * [shownScale].
 */
internal fun gapKeptScale(shownScale: Float, shown: SelectionFrame, gap: Float): Float {
    if (gap == 0f) return shownScale
    val inner = maxOf(shown.halfSize.width, shown.halfSize.height) - gap
    return if (inner <= 0f) shownScale else (shownScale * (inner + gap) - gap) / inner
}

/**
 * What [screenPoint] hits on a Symbol's [frame] (no rotate handle). A fingering's frame is shown so small that its
 * corners' hit circles overlap and cover its middle, so within them the nearest corner counts, and a pen nearer the
 * frame's centre than to any corner moves the Symbol rather than resizing it. With [resizable] false (several
 * Symbols) the corners are no handles: a corner is [FrameHit.Inside], so it moves them.
 */
internal fun symbolFrameHit(
    frame: SelectionFrame,
    placement: PagePlacement,
    screenPoint: Offset,
    handleRadiusPx: Float,
    insideMarginPx: Float,
    minSidePx: Float,
    resizable: Boolean = true,
    gapPx: Float = 0f,
): FrameHit {
    val hit = hitTest(frame, placement, screenPoint, handleRadiusPx, 0f, insideMarginPx, minSidePx, rotatable = false, gapPx = gapPx)
    if (hit !is FrameHit.Corner) return hit
    if (!resizable) return FrameHit.Inside
    val distances = frame.shownAt(placement, minSidePx, gapPx).corners().map { (placement.toScreen(it) - screenPoint).getDistanceSquared() }
    val nearest = distances.indices.minBy { distances[it] }
    val toCentre = (placement.toScreen(frame.center) - screenPoint).getDistanceSquared()
    return if (toCentre < distances[nearest]) FrameHit.Inside else FrameHit.Corner(nearest)
}
