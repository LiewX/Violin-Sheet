package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.TAP_SLOP
import com.violinsheet.core.ink.beyondSlop
import com.violinsheet.core.ink.isSystemCancel

private class Press(val at: TextPress, val down: Offset, val time: Long) {
    var moved = false
    var dragging = false
}

@Composable
internal fun TextPenLayer(
    placements: List<PagePlacement>,
    text: TextModeState,
    boxes: List<TextBox>,
    selection: Long?,
    typing: TextTyping?,
    layouts: TextLayouts,
    selectionColour: Color,
    onPenDown: (pageIndex: Int) -> Unit,
    alpha: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val currentPlacements by rememberUpdatedState(placements)
    val currentBoxes by rememberUpdatedState(boxes)
    val currentSelection by rememberUpdatedState(selection)
    val currentTyping by rememberUpdatedState(typing)
    val currentOnPenDown by rememberUpdatedState(onPenDown)
    val density = LocalDensity.current
    SideEffect {
        val reach = density.textReach()
        text.fingerPress = { position ->
            textPressAt(position, currentPlacements, currentBoxes, currentSelection, currentTyping != null, reach) { b, p ->
                layouts.typedRect(b, p)
            }?.also { currentOnPenDown(it.page.pageIndex) }
        }
    }
    DisposableEffect(text) {
        onDispose { text.fingerPress = null }
    }
    Box(modifier.pointerInput(text, layouts) {
        val tapSlop = TAP_SLOP.toPx()
        val reach = textReach()
        val doubleTap = TextDoubleTap(reach.doubleTap)
        fun pageOf(press: Press) = currentPlacements.firstOrNull { it.pageIndex == press.at.page.pageIndex }
        fun startDrag(press: Press) {
            val id = press.at.id ?: return
            val shown = press.at.shown ?: return
            press.dragging = text.startDrag(id, press.at.grip, shown, press.at.page.pageSize, press.at.point)
        }
        awaitPointerEventScope {
            var pointer: PointerId? = null
            var press: Press? = null
            var fieldPointer: PointerId? = null
            var fieldDown = Offset.Zero
            var fieldMoved = false
            fun abandon() {
                val open = press
                when {
                    open == null -> Unit
                    open.dragging -> text.endDrag()
                    open.moved && open.at.id == null -> text.penDragFromPage()
                }
                press = null
                pointer = null
            }
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    for (change in event.changes) {
                        if (change.type != PointerType.Stylus) continue
                        val open = press
                        when {
                            change.pressed && !change.previousPressed -> {
                                abandon()
                                fieldPointer = null
                                if (change.isConsumed) continue
                                if (currentTyping != null && text.typedRect?.contains(change.position) == true) {
                                    fieldPointer = change.id
                                    fieldDown = change.position
                                    fieldMoved = false
                                    change.consume()
                                    continue
                                }
                                val at = textPressAt(
                                    change.position, currentPlacements, currentBoxes, currentSelection, currentTyping != null, reach,
                                ) { b, p -> layouts.typedRect(b, p) } ?: continue
                                currentOnPenDown(at.page.pageIndex)
                                pointer = change.id
                                press = Press(at, change.position, change.uptimeMillis)
                                change.consume()
                            }
                            change.id == fieldPointer -> {
                                if (!fieldMoved && beyondSlop(fieldDown, change.position, tapSlop)) fieldMoved = true
                                if (!change.pressed) {
                                    fieldPointer = null
                                    when {
                                        event.isSystemCancel() -> Unit
                                        fieldMoved -> text.requestSelection(fieldDown, change.position)
                                        else -> text.requestCursor(change.position)
                                    }
                                } else if (fieldMoved) {
                                    text.requestSelection(fieldDown, change.position)
                                }
                                change.consume()
                            }
                            open == null || change.id != pointer -> Unit
                            change.pressed -> {
                                if (!open.moved && beyondSlop(open.down, change.position, tapSlop)) {
                                    open.moved = true
                                    doubleTap.forget()
                                    startDrag(open)
                                }
                                if (open.dragging) pageOf(open)?.let { text.dragTo(it.toPage(change.position)) }
                                change.consume()
                            }
                            else -> {
                                press = null
                                pointer = null
                                if (event.isSystemCancel()) {
                                    if (open.dragging) text.cancelDrag()
                                } else {
                                    lift(open, change.position, tapSlop, doubleTap, text, ::startDrag, ::pageOf)
                                }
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
        val draft = typing?.draft
        val page = draft?.let { placements.firstOrNull { p -> p.pageIndex == it.pageIndex } }
        if (draft != null && page != null) {
            Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }) { TextEditor(draft, page, layouts, text) }
        }
        if (typing == null) TextFrame(placements, boxes, selection, layouts, selectionColour, Modifier.fillMaxSize())
    }
}

private fun lift(
    press: Press,
    position: Offset,
    tapSlop: Float,
    doubleTap: TextDoubleTap,
    text: TextModeState,
    startDrag: (Press) -> Unit,
    pageOf: (Press) -> PagePlacement?,
) {
    if (!press.moved && beyondSlop(press.down, position, tapSlop)) {
        press.moved = true
        doubleTap.forget()
        startDrag(press)
    }
    val id = press.at.id
    when {
        press.dragging -> {
            pageOf(press)?.let { text.dragTo(it.toPage(position)) }
            text.endDrag()
        }
        press.moved -> if (id == null) text.penDragFromPage()
        id == null -> {
            doubleTap.forget()
            text.penTap(press.at.page.pageIndex, press.at.point, null)
        }
        doubleTap.tap(id, press.time, press.down) -> text.penDoubleTap(id)
        else -> text.penTap(press.at.page.pageIndex, press.at.point, id)
    }
}
