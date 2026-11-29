package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.feature.annotation.edit.gapKeptScale

/**
 * Where [corner] of the real [frame] goes after the pen moved by [penMove] from a resize's start: the movement is put
 * on the frame as [shown] (its corner follows the pen there, [gap] around the glyph), and the scale that gives is
 * applied to the real frame. resize then keeps the Page-edge and 2 pt limits. On a tiny glyph this keeps the gain to
 * the shown frame's, not the glyph's.
 */
internal fun resizeTarget(frame: SelectionFrame, shown: SelectionFrame, gap: Float, corner: Int, penMove: Offset): Offset {
    val shownCorners = shown.corners()
    val shownAnchor = shownCorners[(corner + 2) % 4]
    val shownDiagonal = shownCorners[corner] - shownAnchor
    val pen = shownCorners[corner] + penMove - shownAnchor
    val lengthSquared = shownDiagonal.getDistanceSquared()
    val shownScale = if (lengthSquared == 0f) 1f else (pen.x * shownDiagonal.x + pen.y * shownDiagonal.y) / lengthSquared
    val scale = gapKeptScale(shownScale, shown, gap)
    val real = frame.corners()
    val anchor = real[(corner + 2) % 4]
    return anchor + (real[corner] - anchor) * scale
}
