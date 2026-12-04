package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.feature.annotation.edit.EDIT_FRAME_GAP
import kotlin.math.min

private val FRAME_LINE = 1.dp
private val DASH_ON = 6.dp
private val DASH_OFF = 4.dp
private val HANDLE_WIDTH = 6.dp
private val HANDLE_LENGTH = 22.dp

@Composable
internal fun TextFrame(
    placements: List<PagePlacement>,
    boxes: List<TextBox>,
    selection: Long?,
    layouts: TextLayouts,
    colour: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val box = selection?.let { id -> boxes.firstOrNull { it.id == id } } ?: return@Canvas
        val page = placements.firstOrNull { it.pageIndex == box.pageIndex } ?: return@Canvas
        val shown = layouts.typedRect(box, page)
        val frame = Rect(page.toScreen(shown.topLeft), page.toScreen(shown.bottomRight)).inflate(EDIT_FRAME_GAP.toPx())
        val dash = PathEffect.dashPathEffect(floatArrayOf(DASH_ON.toPx(), DASH_OFF.toPx()))
        drawRect(colour, frame.topLeft, frame.size, style = Stroke(width = FRAME_LINE.toPx(), pathEffect = dash))
        val pill = Size(HANDLE_WIDTH.toPx(), min(HANDLE_LENGTH.toPx(), frame.height))
        for (x in listOf(frame.left, frame.right)) {
            drawRoundRect(
                colour, Offset(x - pill.width / 2, frame.center.y - pill.height / 2), pill, CornerRadius(pill.width / 2),
            )
        }
    }
}
