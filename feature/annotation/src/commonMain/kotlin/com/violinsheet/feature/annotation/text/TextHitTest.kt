package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.feature.annotation.edit.EDIT_FRAME_GAP
import com.violinsheet.feature.annotation.edit.pagePoints
import kotlin.math.abs
import kotlin.math.max

private val TEXT_TAP_REACH = 8.dp
private val HANDLE_INSIDE = 6.dp
private val HANDLE_OUTSIDE = 24.dp
private val DOUBLE_TAP_SLOP = 24.dp
private const val DOUBLE_TAP_MILLIS = 300L

internal class TextReach(val tap: Float, val gap: Float, val handleInside: Float, val handleOutside: Float, val doubleTap: Float)

internal fun Density.textReach() = TextReach(
    TEXT_TAP_REACH.toPx(), EDIT_FRAME_GAP.toPx(), HANDLE_INSIDE.toPx(), HANDLE_OUTSIDE.toPx(), DOUBLE_TAP_SLOP.toPx(),
)

internal class TextPress(val page: PagePlacement, val point: Offset, val id: Long?, val grip: TextGrip, val shown: Rect?)

internal fun textPressAt(
    screenPoint: Offset,
    placements: List<PagePlacement>,
    boxes: List<TextBox>,
    selection: Long?,
    typing: Boolean,
    reach: TextReach,
    shown: (TextBox, PagePlacement) -> Rect,
): TextPress? {
    if (!typing) selectedPress(screenPoint, placements, boxes, selection, reach, shown)?.let { return it }
    val page = placements.firstOrNull { it.holds(screenPoint) } ?: return null
    val point = page.toPage(screenPoint)
    val tapReach = page.pagePoints(reach.tap)
    val hit = boxes
        .filter { it.pageIndex == page.pageIndex }
        .map { it to shown(it, page) }
        .filter { (_, rect) -> rect.inflate(tapReach).contains(point) }
        .maxByOrNull { (box, _) -> box.id }
    return TextPress(page, point, hit?.first?.id, TextGrip.Move, hit?.second)
}

internal fun linkAt(
    screenPoint: Offset,
    placements: List<PagePlacement>,
    boxes: List<TextBox>,
    typingId: Long?,
    reach: TextReach,
    shown: (TextBox, PagePlacement) -> Rect,
): TextBox? {
    val page = placements.firstOrNull { it.holds(screenPoint) } ?: return null
    val point = page.toPage(screenPoint)
    val tapReach = page.pagePoints(reach.tap)
    return boxes
        .filter { it.pageIndex == page.pageIndex && it.link != null && it.id != typingId }
        .filter { shown(it, page).inflate(tapReach).contains(point) }
        .maxByOrNull { it.id }
}

private fun selectedPress(
    screenPoint: Offset,
    placements: List<PagePlacement>,
    boxes: List<TextBox>,
    selection: Long?,
    reach: TextReach,
    shown: (TextBox, PagePlacement) -> Rect,
): TextPress? {
    val box = selection?.let { id -> boxes.firstOrNull { it.id == id } } ?: return null
    val page = placements.firstOrNull { it.pageIndex == box.pageIndex } ?: return null
    val rect = shown(box, page)
    val point = page.toPage(screenPoint)
    val handle = handleAt(rect, point, page.pagePoints(reach.handleInside), page.pagePoints(reach.handleOutside))
    if (handle != null) return TextPress(page, point, box.id, handle, rect)
    val frame = rect.inflate(page.pagePoints(max(reach.gap, reach.tap)))
    return if (frame.contains(point)) TextPress(page, point, box.id, TextGrip.Move, rect) else null
}

private fun handleAt(rect: Rect, point: Offset, inside: Float, outside: Float): TextGrip? {
    if (abs(point.y - rect.center.y) > max(outside, rect.height / 2)) return null
    val toCentre = abs(point.x - rect.center.x)
    val outLeft = rect.left - point.x
    val outRight = point.x - rect.right
    return when {
        outLeft in -inside..outside && abs(outLeft) < toCentre -> TextGrip.Left
        outRight in -inside..outside && abs(outRight) < toCentre -> TextGrip.Right
        else -> null
    }
}

internal class TextDoubleTap(private val slop: Float) {
    private class Tap(val id: Long, val time: Long, val at: Offset)

    private var last: Tap? = null

    fun tap(id: Long, timeMillis: Long, screenPoint: Offset): Boolean {
        val before = last
        val double = before != null && before.id == id && timeMillis - before.time in 0..DOUBLE_TAP_MILLIS &&
            (screenPoint - before.at).getDistance() <= slop
        last = if (double) null else Tap(id, timeMillis, screenPoint)
        return double
    }

    fun forget() {
        last = null
    }
}
