package com.violinsheet.feature.annotation

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.violinsheet.core.ink.FRAME_MIN_SIDE
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.INK_TAP_REACH
import com.violinsheet.core.ink.INSIDE_MARGIN
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.TAP_SLOP
import com.violinsheet.core.ink.beyondSlop
import com.violinsheet.core.ink.hitTest
import com.violinsheet.core.ink.isEraseHeld
import com.violinsheet.core.ink.isSystemCancel

private class MisfitPress(val pageIndex: Int, val down: Offset, val downOnPage: Offset) {
    var lastOnPage = downOnPage
    var moved = false
}

internal fun Modifier.misfitPen(
    misfit: MisfitEditing,
    placements: () -> List<PagePlacement>,
    onPenDown: (pageIndex: Int) -> Unit,
): Modifier = pointerInput(misfit) {
    val tapSlop = TAP_SLOP.toPx()
    val inkReach = INK_TAP_REACH.toPx()
    awaitPointerEventScope {
        var penPointer: PointerId? = null
        var press: MisfitPress? = null
        fun abandon() {
            press?.let { misfit.penUp(it.lastOnPage, moved = true, cancelled = false) }
            press = null
            penPointer = null
        }
        fun follow(open: MisfitPress, position: Offset) {
            val page = placements().firstOrNull { it.pageIndex == open.pageIndex } ?: return
            open.lastOnPage = page.toPage(position)
            if (!open.moved) open.moved = beyondSlop(open.down, position, tapSlop)
            if (open.moved) misfit.dragTo(open.lastOnPage)
        }
        try {
            while (true) {
                // The Initial pass: on the Main pass the layers inside would take the pen first.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                for (change in event.changes) {
                    if (change.type != PointerType.Stylus) continue
                    val open = press
                    when {
                        change.pressed && !change.previousPressed -> {
                            abandon()
                            val page = if (event.isEraseHeld()) null else misfit.pageHit(change.position, placements(), this)
                            if (page == null) {
                                misfit.clear()
                                continue
                            }
                            placements().firstOrNull { it.holds(change.position) }?.let { onPenDown(it.pageIndex) }
                            val point = page.toPage(change.position)
                            penPointer = change.id
                            press = MisfitPress(page.pageIndex, change.position, point)
                            misfit.penDown(page.pageIndex, point, page.pageSize)
                            change.consume()
                        }
                        open == null || change.id != penPointer -> Unit
                        change.pressed -> {
                            follow(open, change.position)
                            change.consume()
                        }
                        else -> {
                            val cancelled = event.isSystemCancel()
                            if (!cancelled) follow(open, change.position)
                            val tapped = misfit.penUp(open.lastOnPage, open.moved, cancelled)
                            val page = placements().firstOrNull { it.pageIndex == open.pageIndex }
                            if (tapped && page != null) {
                                misfit.tapAt(page.pageIndex, open.downOnPage, inkReach / page.scale, tapSlop / page.scale)
                            }
                            press = null
                            penPointer = null
                            change.consume()
                        }
                    }
                }
            }
        } finally {
            abandon()
        }
    }
}

internal fun MisfitEditing.pageHit(position: Offset, placements: List<PagePlacement>, density: Density): PagePlacement? = with(density) {
    fun onFrame(pageIndex: Int, frame: SelectionFrame, gap: Dp) = placements.firstOrNull { it.pageIndex == pageIndex }?.takeIf { page ->
        hitTest(
            frame, page, position, handleRadiusPx = 0f, rotateHandleDistancePx = 0f, INSIDE_MARGIN.toPx(), FRAME_MIN_SIDE.toPx(),
            rotatable = false, gapPx = gap.toPx(),
        ) != FrameHit.Outside
    }
    when (val misfit = current) {
        Misfit.Ink -> selection?.let { onFrame(it.pageIndex, it.frame, misfit.frameGap) }
        Misfit.Edit -> editSelection?.let { onFrame(it.pageIndex, it.frame, misfit.frameGap) }
        null -> null
        else -> unionFrame()?.let { (pageIndex, frame) -> onFrame(pageIndex, frame, misfit.frameGap) }
    }
}
