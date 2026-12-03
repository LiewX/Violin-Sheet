package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.HANDLE_DRAWN_RADIUS
import com.violinsheet.core.ink.HANDLE_HIT_RADIUS
import com.violinsheet.core.ink.INSIDE_MARGIN
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.hitTest
import com.violinsheet.feature.annotation.edit.symbol.EndShape
import com.violinsheet.feature.annotation.edit.symbol.HairpinShape
import com.violinsheet.feature.annotation.edit.symbol.SlurHandle

/** Whether the pen at [now] has gone further than [slopPx] from [down] (screen px): a drag, not a tap. */
internal fun beyondSlop(down: Offset, now: Offset, slopPx: Float): Boolean = (now - down).getDistanceSquared() > slopPx * slopPx

/**
 * The tool a pen gesture uses, decided once at pen down: the Eraser while the side button is held ([eraseHeld]), with
 * any tool, else the [chosen] one.
 */
internal fun editToolForGesture(chosen: EditTool, eraseHeld: Boolean): EditTool = if (eraseHeld) EditTool.Eraser else chosen

/** A screen distance [px] as Page points on [placement]. */
internal fun PagePlacement.pagePoints(px: Float): Float = px / scale

/**
 * What a pen down catches on a Symbol selection: a resize [Handle] (a corner), a selected slur's or hairpin's handle
 * dot ([Reshape]), a [Move], or [None] (not on the selection).
 */
internal sealed interface Catch {
    data class Handle(val corner: Int) : Catch
    data class Reshape(val handle: SlurHandle) : Catch
    data object Move : Catch
    data object None : Catch
}

/**
 * The one catch predicate for a Symbol selection's [frame] with [tool], at [screenPoint]. The Symbol tool catches only on
 * a drawn corner dot or inside the drawn frame, so a tap right next to it places a new Symbol (#32); the Lasso keeps the
 * wider reach of Ink's lasso (24 dp corners, 8 dp inside margin). Several Symbols ([single] false) only move. A slur
 * or hairpin selected alone ([ends]), both tools: 1) an end dot within the corner radius, but no more than a quarter of
 * the chord on screen, so the middle half of a short tie still moves it (a hairpin's dots, apart at its shown frame's
 * edges, always catch within their drawn radius, Q16; the nearer dot wins); 2) its drawn curve or lines within
 * [SLUR_CURVE_REACH] move it (so a short tie's curve beats its direction dot); 3) a slur's direction dot within the
 * corner radius (a hairpin has none, #17); 4) anywhere inside its frame moves it (#34), under the arch or between and
 * beside a hairpin's lines too. Its frame has no corner handles (no corner resize): a corner counts as inside. See
 * [symbolFrameHit] for the frame's geometry.
 */
internal fun symbolCatch(
    tool: EditTool,
    frame: SelectionFrame,
    single: Boolean,
    placement: PagePlacement,
    screenPoint: Offset,
    density: Density,
    minSidePx: Float,
    gapPx: Float = 0f,
    ends: EndShape? = null,
): Catch = with(density) {
    val symbolTool = tool == EditTool.Symbol || tool == EditTool.Cover
    val radius = (if (symbolTool) HANDLE_DRAWN_RADIUS else HANDLE_HIT_RADIUS).toPx()
    val margin = if (symbolTool) 0f else INSIDE_MARGIN.toPx()
    if (ends != null) {
        fun distance(handle: SlurHandle) =
            (placement.toScreen(ends.dotOn(handle, placement, density, frame, minSidePx, gapPx)) - screenPoint).getDistance()
        val capped = minOf(radius, (placement.toScreen(ends.end) - placement.toScreen(ends.start)).getDistance() / 4)
        // A hairpin's dots sit apart at the frame's edges (Q16): each catches at least within its drawn radius.
        val endRadius = if (ends is HairpinShape) maxOf(HANDLE_DRAWN_RADIUS.toPx(), capped) else capped
        val end = listOf(SlurHandle.Start, SlurHandle.End).filter { distance(it) <= endRadius }.minByOrNull { distance(it) }
        if (end != null) return Catch.Reshape(end)
        if (ends.touches(placement.toPage(screenPoint), placement.pagePoints(SLUR_CURVE_REACH.toPx()))) return Catch.Move
        if (SlurHandle.Direction in ends.handles && distance(SlurHandle.Direction) <= radius) {
            return Catch.Reshape(SlurHandle.Direction)
        }
    }
    // A slur's or hairpin's corner must never be a Handle: asFrameHit would map its index onto a SlurHandle and start a
    // reshape.
    when (val hit = symbolFrameHit(frame, placement, screenPoint, radius, margin, minSidePx, single && ends == null, gapPx)) {
        is FrameHit.Corner -> Catch.Handle(hit.index)
        FrameHit.Inside -> Catch.Move
        // No rotate handle on a Symbol frame (rotatable false).
        else -> Catch.None
    }
}

/**
 * How far from its drawn curve a selected slur's curve catches the pen as a move, before its direction dot is tried:
 * small, so a short tie's curve moves it rather than flipping it, and the dot stays reachable just outside the arch
 * (#16, #34). The rest of the frame moves it too. An unselected slur keeps the 8 dp tap reach.
 */
internal val SLUR_CURVE_REACH = 3.dp

/** The gap on screen between a slur's curve and its direction dot's edge (#16 Q14). */
private val DIRECTION_DOT_GAP = 2.dp

/**
 * Where [handle]'s dot of this selected slur or hairpin is, Page points, on [placement]: the one position both drawing
 * and the catch use. A slur's direction dot sits just outside the arch: its drawn radius plus [DIRECTION_DOT_GAP] off
 * the line. A hairpin's end dot touches the inside of its selection [frame] as shown ([minSidePx] a side at least,
 * [gapPx] off it, as SelectionOverlay draws it) on its end's side, or sits at the end where that is further out: on a
 * short hairpin the two dots stay full size and apart, away from its ends (Q16). A slur ignores the frame.
 */
internal fun EndShape.dotOn(
    handle: SlurHandle,
    placement: PagePlacement,
    density: Density,
    frame: SelectionFrame,
    minSidePx: Float,
    gapPx: Float,
): Offset {
    val radius = placement.pagePoints(with(density) { HANDLE_DRAWN_RADIUS.toPx() })
    val dot = dot(handle, radius + placement.pagePoints(with(density) { DIRECTION_DOT_GAP.toPx() }))
    if (this !is HairpinShape || handle == SlurHandle.Direction) return dot
    // The frame is unturned (a Symbol frame never turns), so its edges are centre ± half width.
    val shown = frame.shownAt(placement, minSidePx, gapPx)
    // Start sits on the left and End on the right, unless they have crossed over.
    val onRight = if (handle == SlurHandle.End) end.x >= start.x else start.x > end.x
    val x = if (onRight) {
        maxOf(dot.x, shown.center.x + shown.halfSize.width - radius)
    } else {
        minOf(dot.x, shown.center.x - shown.halfSize.width + radius)
    }
    return Offset(x, dot.y)
}

internal fun penDownTarget(
    tool: EditTool,
    selection: EditSelection?,
    placements: List<PagePlacement>,
    screenPoint: Offset,
    density: Density,
    minSidePx: Float,
    gapPx: Float,
): Pair<PagePlacement, FrameHit>? {
    val selectedPage = selection?.let { s -> placements.firstOrNull { it.pageIndex == s.pageIndex } }
    if (selection != null && selectedPage != null) {
        val hit = symbolCatch(tool, selection.frame, selection.resizable, selectedPage, screenPoint, density, minSidePx, gapPx, selection.ends?.shape)
            .asFrameHit()
        if (hit != FrameHit.Outside) return selectedPage to hit
    }
    return placements.firstOrNull { it.holds(screenPoint) }?.let { it to FrameHit.Outside }
}

/** [this] as the pen layer hands it to the Edit input. */
internal fun Catch.asFrameHit(): FrameHit = when (this) {
    is Catch.Handle -> FrameHit.Corner(corner)
    // A slur alone has no corner handles, so its dots take the corner indices (EditInput.penDown).
    is Catch.Reshape -> FrameHit.Corner(handle.ordinal)
    Catch.Move -> FrameHit.Inside
    Catch.None -> FrameHit.Outside
}

/** Whether a pen down that misses the selection's catch (#32) skips the selected Symbols when it looks for one to select. */
internal fun missSkipsSelected(tool: EditTool): Boolean = tool == EditTool.Symbol || tool == EditTool.Cover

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
