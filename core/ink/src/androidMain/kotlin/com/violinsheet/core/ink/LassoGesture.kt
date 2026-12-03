package com.violinsheet.core.ink

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density

/** The pen's gestures with the Lasso tool: drawing a lasso, tapping a stroke, dragging the selection. */
internal class LassoGesture(private val state: InkLayerState, density: Density) {
    private val lassoStepSquared = with(density) { LASSO_STEP.toPx() }.let { it * it }
    private val tapSlop = with(density) { TAP_SLOP.toPx() }
    private val tapReach = with(density) { INK_TAP_REACH.toPx() }
    private val handleHitRadius = with(density) { HANDLE_HIT_RADIUS.toPx() }
    private val rotateHandleDistance = with(density) { ROTATE_HANDLE_DISTANCE.toPx() }
    private val insideMargin = with(density) { INSIDE_MARGIN.toPx() }
    private val frameMinSide = with(density) { FRAME_MIN_SIDE.toPx() }

    // The Page a drag on the selection runs on. Each event goes through that Page's current placement, so a finger
    // zoom mid-drag keeps the drag under the pen.
    var dragPage: Int? = null
        private set

    private var down = Offset.Zero
    private var downOnPage = Offset.Zero
    private var moved = false

    val lassoing get() = state.lassoPage != null

    fun dragTo(position: Offset) {
        val page = dragPage ?: return
        if (!moved) moved = beyondSlop(down, position, tapSlop)
        // Only where the pen is now matters, so the historical positions are skipped.
        if (moved) state.placementOf(page)?.let { state.lasso.dragTo(it.toPage(position)) }
    }

    fun liftDrag(position: Offset) {
        dragTo(position)
        val page = dragPage?.let(state::placementOf)
        endDrag(cancelled = !moved)
        if (!moved && page != null) tap(page, downOnPage)
    }

    fun endDrag(cancelled: Boolean) {
        dragPage = null
        state.lasso.endDrag(cancelled)
    }

    private fun tap(page: PagePlacement, at: Offset) =
        state.lasso.tapAt(page.pageIndex, at, slop = tapReach / page.scale, near = tapSlop / page.scale)

    fun lassoTo(position: Offset) {
        val page = state.lassoPage?.let(state::placementOf) ?: return
        if (!moved) moved = beyondSlop(down, position, tapSlop)
        val last = state.lassoPoints.lastOrNull()
        if (last != null && (page.toScreen(last) - position).getDistanceSquared() < lassoStepSquared) return
        state.lassoPoints.add(page.toPageWithin(position))
    }

    fun endLasso(cancelled: Boolean) {
        val pageIndex = state.lassoPage ?: return
        val points = state.lassoPoints.toList()
        state.lassoPage = null
        state.lassoPoints.clear()
        if (cancelled) return
        val page = state.placementOf(pageIndex)
        if (!moved && page != null) tap(page, points.first()) else state.lasso.lassoDone(pageIndex, points)
    }

    /**
     * Pen down with the Lasso tool: a drag if it hits the selection's frame or handles, else a new lasso on the Page
     * under the pen (none between Pages).
     */
    fun begin(position: Offset) {
        down = position
        moved = false
        val selected = state.selection
        val onPage = selected?.let { state.placementOf(it.pageIndex) }
        val hit = if (selected != null && onPage != null) {
            hitTest(selected.frame, onPage, position, handleHitRadius, rotateHandleDistance, insideMargin, frameMinSide)
        } else {
            FrameHit.Outside
        }
        val kind = when (hit) {
            FrameHit.RotateHandle -> DragKind.Rotate
            is FrameHit.Corner -> DragKind.Resize(hit.index)
            FrameHit.Inside -> DragKind.Move
            FrameHit.Outside -> null
        }
        if (kind != null && onPage != null) {
            dragPage = onPage.pageIndex
            downOnPage = onPage.toPage(position)
            state.lasso.beginDrag(kind, downOnPage, onPage.pageSize)
            return
        }
        state.lasso.penDownOutside()
        val page = state.pageAt(position) ?: return
        state.lassoPage = page.pageIndex
        state.lassoPoints.add(page.toPageWithin(position))
    }
}
