package com.violinsheet.feature.annotation.edit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.violinsheet.core.ink.FRAME_MIN_SIDE
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.LASSO_STEP
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.ROTATE_HANDLE_DISTANCE
import com.violinsheet.core.ink.TAP_SLOP
import com.violinsheet.core.ink.beyondSlop
import com.violinsheet.core.ink.drawLasso
import com.violinsheet.core.ink.drawSelectionFrame
import com.violinsheet.core.ink.drawSizeCircle
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.isEraseHeld
import com.violinsheet.core.ink.isSystemCancel
import com.violinsheet.core.ink.HANDLE_DRAWN_RADIUS
import com.violinsheet.feature.annotation.edit.symbol.SlurHandle

// Screen distances, whatever the zoom. A pen that stays within TAP_SLOP of where it went down tapped.
private val TAP_REACH = 8.dp
private val ERASE_REACH = 4.dp

/** The pen gesture in progress: on a Symbol or empty Page ([Press]), the Lasso's loop, or an erase. */
private sealed interface Gesture {
    class Press(val pageIndex: Int, val down: Offset, var lastOnPage: Offset, var moved: Boolean = false) : Gesture

    data object Loop : Gesture

    data object Erase : Gesture
}

/**
 * Edit mode's pen input over the Pages at [placements], sent to [edit] in Page coordinates, the Lasso's loop drawn as
 * it goes, and the frame of [selection] drawn on top in [frameColour] (corner handles for one Symbol only, no rotate
 * handle). Only the pen counts: a finger's change is never consumed, so navigation still gets it. The S Pen side
 * button held at pen down erases Symbols, whatever the tool; on the All target [edit] erases Ink too, and the
 * [eraser]'s size circle shows under the pen while the side button is held.
 */
@Composable
internal fun EditPenLayer(
    placements: List<PagePlacement>,
    edit: EditInput,
    tool: EditTool,
    selection: EditSelection?,
    frameColour: Color,
    onPenDown: (pageIndex: Int) -> Unit,
    eraser: Eraser,
    allTarget: Boolean,
    onGesture: (open: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onEraseHover: (Boolean) -> Unit = {},
) {
    val currentOnEraseHover by rememberUpdatedState(onEraseHover)
    val currentOnPenDown by rememberUpdatedState(onPenDown)
    val currentOnGesture by rememberUpdatedState(onGesture)
    val currentPlacements by rememberUpdatedState(placements)
    val currentTool by rememberUpdatedState(tool)
    val currentSelection by rememberUpdatedState(selection)
    val currentEraser by rememberUpdatedState(eraser)
    val currentAllTarget by rememberUpdatedState(allTarget)
    var sizeCircle by remember { mutableStateOf<Pair<Offset, Float>?>(null) }
    val framePath = remember { Path() }
    val loopPath = remember { Path() }
    val density = LocalDensity.current
    val loopDash = remember(density) { with(density) { PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())) } }
    val loop = remember(edit, density) {
        with(density) { EditLoopGesture(edit, { currentPlacements }, LASSO_STEP.toPx(), TAP_SLOP.toPx(), TAP_REACH.toPx()) }
    }
    Box(modifier.pointerInput(edit, loop) {
        val tapSlop = TAP_SLOP.toPx()
        val tapReach = TAP_REACH.toPx()
        val eraseReach = ERASE_REACH.toPx()
        val minSide = FRAME_MIN_SIDE.toPx()
        val gap = EDIT_FRAME_GAP.toPx()
        fun placementOf(pageIndex: Int) = currentPlacements.firstOrNull { it.pageIndex == pageIndex }
        fun pageAt(screen: Offset) = currentPlacements.firstOrNull { it.holds(screen) }
        fun circleAt(screen: Offset) = pageAt(screen)?.let { screen to currentEraser.size / 2 * it.scale }
        awaitPointerEventScope {
            var penPointer: PointerId? = null
            var gesture: Gesture? = null
            var eraseCircle = false
            var eraseHover = false
            val erase = EditEraseGesture(edit, ::pageAt, eraseReach)
            fun eraseAt(screen: Offset) {
                erase.at(screen)
                if (eraseCircle) sizeCircle = circleAt(screen)
            }
            // Ends the open gesture with no lift seen (a lost lift, or leaving the screen): a drag, a placement and an
            // erase are kept as done so far; a placement lands where it was last shown (#27 design 7a.2), so a slur
            // goes from the down point to lastOnPage (a first tap that never left the slop leaves its start pending,
            // #16 Q8). A loop is dropped, as Ink's lasso.
            fun abandon() {
                when (val open = gesture) {
                    is Gesture.Press -> edit.penUp(open.lastOnPage, moved = true, cancelled = false)
                    Gesture.Loop -> loop.lift(emptyList(), cancelled = true)
                    Gesture.Erase -> edit.endErase(cancelled = false)
                    null -> Unit
                }
                gesture = null
                penPointer = null
                sizeCircle = null
                currentOnGesture(false)
            }
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    for (change in event.changes) {
                        if (change.type != PointerType.Stylus) continue
                        val open = gesture
                        when {
                            change.pressed && !change.previousPressed -> {
                                abandon()
                                // misfitPen took this pen down: it moves a selection of the other target.
                                if (change.isConsumed) continue
                                pageAt(change.position)?.let { currentOnPenDown(it.pageIndex) }
                                // Decided once, at pen down: pressing or releasing the side button mid-gesture
                                // changes nothing until the pen lifts.
                                if (editToolForGesture(currentTool, event.isEraseHeld()) == EditTool.Eraser) {
                                    penPointer = change.id
                                    gesture = Gesture.Erase
                                    currentOnGesture(true)
                                    eraseCircle = currentAllTarget
                                    erase.begin(change.position)
                                    if (eraseCircle) sizeCircle = circleAt(change.position)
                                    change.consume()
                                    continue
                                }
                                val (page, hit) = penDownTarget(currentTool, currentSelection, currentPlacements, change.position, this, minSide, gap)
                                    ?: continue
                                val point = page.toPage(change.position)
                                penPointer = change.id
                                currentOnGesture(true)
                                val startsLoop = edit.penDown(page.pageIndex, point, page.pageSize, page.pagePoints(tapReach), hit, page.pagePoints(minSide), page.pagePoints(gap))
                                gesture = if (startsLoop) {
                                    loop.begin(page.pageIndex, change.position)
                                    Gesture.Loop
                                } else {
                                    Gesture.Press(page.pageIndex, change.position, point)
                                }
                                change.consume()
                            }
                            !change.pressed && open == null -> {
                                val held = currentAllTarget && event.type != PointerEventType.Exit && event.isEraseHeld()
                                sizeCircle = if (held) circleAt(change.position) else null
                                val sideHeld = event.type != PointerEventType.Exit && pageAt(change.position) != null && event.isEraseHeld()
                                if (sideHeld != eraseHover) {
                                    eraseHover = sideHeld
                                    currentOnEraseHover(sideHeld)
                                }
                            }
                            open == null || change.id != penPointer -> Unit
                            change.pressed -> {
                                when (open) {
                                    is Gesture.Press -> {
                                        // Through the Page's placement now, so a finger zoom mid-drag keeps it under the pen.
                                        val page = placementOf(open.pageIndex)
                                        if (page != null) {
                                            open.lastOnPage = page.toPage(change.position)
                                            if (!open.moved) open.moved = beyondSlop(open.down, change.position, tapSlop)
                                            // Within the slop it is still a tap: the Symbol doesn't wobble under it.
                                            if (open.moved) edit.dragTo(open.lastOnPage)
                                        }
                                    }
                                    Gesture.Loop -> {
                                        for (h in change.historical) loop.to(h.position)
                                        loop.to(change.position)
                                    }
                                    Gesture.Erase -> {
                                        for (h in change.historical) eraseAt(h.position)
                                        eraseAt(change.position)
                                    }
                                }
                                change.consume()
                            }
                            else -> {
                                // Palm rejection or a system gesture took the pen: the gesture is undone.
                                val cancelled = event.isSystemCancel()
                                when (open) {
                                    is Gesture.Press -> {
                                        val page = placementOf(open.pageIndex)
                                        val up = page?.toPage(change.position) ?: open.lastOnPage
                                        if (!cancelled && page != null) {
                                            if (!open.moved) open.moved = beyondSlop(open.down, change.position, tapSlop)
                                            // The lift's own position counts: a drag ends where the pen left the Page.
                                            if (open.moved) edit.dragTo(up)
                                        }
                                        edit.penUp(up, open.moved, cancelled)
                                    }
                                    // The lift's own point is touched too, and closes the loop.
                                    Gesture.Loop -> loop.lift(change.historical.map { it.position } + change.position, cancelled)
                                    Gesture.Erase -> erase.lift(change.historical.map { it.position } + change.position, cancelled)
                                }
                                gesture = null
                                penPointer = null
                                sizeCircle = null
                                currentOnGesture(false)
                                change.consume()
                            }
                        }
                    }
                }
            } finally {
                abandon()
            }
        }
    }) {
        // The loop being drawn: a dashed outline, as Ink's lasso.
        Canvas(Modifier.fillMaxSize()) {
            val page = loop.pageIndex?.let { index -> placements.firstOrNull { it.pageIndex == index } } ?: return@Canvas
            drawLasso(page, loop.points, loopPath, loopDash)
        }
        Canvas(Modifier.fillMaxSize()) {
            sizeCircle?.let { (center, radius) -> drawSizeCircle(center, radius) }
        }
        Canvas(Modifier.fillMaxSize()) {
            val selected = selection ?: return@Canvas
            val page = placements.firstOrNull { it.pageIndex == selected.pageIndex } ?: return@Canvas
            drawSelectionFrame(selected.frame, selected.preview, page, frameColour, framePath, rotatable = false, handles = selected.resizable, gap = EDIT_FRAME_GAP)
            // A slur alone: its start, end and direction dots in the corner handles' look, moving with the frame (#16 Q3,
            // Q14: the direction dot outside the arch); a hairpin alone: its two end dots on the centre line (#17).
            val ends = selected.ends?.shape ?: return@Canvas
            for (handle in ends.handles) {
                val dot = ends.dotOn(handle, page, this, selected.frame, FRAME_MIN_SIDE.toPx(), EDIT_FRAME_GAP.toPx()).let { selected.preview?.apply(it) ?: it }
                drawCircle(frameColour, HANDLE_DRAWN_RADIUS.toPx(), page.toScreen(dot))
            }
        }
    }
}
