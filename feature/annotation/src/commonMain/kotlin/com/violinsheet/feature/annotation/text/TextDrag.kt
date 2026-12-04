package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.text.TextBox

private const val MIN_WIDTH_IN_SIZES = 2f

internal enum class TextGrip { Move, Left, Right }

internal class TextDrag(
    val before: TextBox,
    private val shown: Rect,
    private val page: Size,
    private val grip: TextGrip,
    private val start: Offset,
) {
    fun at(point: Offset): TextBox {
        val delta = point - start
        return if (grip == TextGrip.Move) moved(delta) else widened(delta.x)
    }

    private fun moved(delta: Offset): TextBox {
        val left = (shown.left + delta.x).coerceAtMost(page.width - shown.width).coerceAtLeast(0f)
        val top = (shown.top + delta.y).coerceAtMost(page.height - shown.height).coerceAtLeast(0f)
        return if (left == shown.left && top == shown.top) before else before.copy(x = left, y = top)
    }

    private fun widened(dx: Float): TextBox {
        val minWidth = MIN_WIDTH_IN_SIZES * before.size
        val width = if (grip == TextGrip.Right) {
            (shown.width + dx).coerceAtMost(page.width - shown.left).coerceAtLeast(minWidth)
        } else {
            (shown.width - dx).coerceAtMost(shown.right).coerceAtLeast(minWidth)
        }
        val left = if (grip == TextGrip.Right) shown.left else shown.right - width
        return if (left == shown.left && width == shown.width) before else before.copy(x = left, width = width)
    }
}
