package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.text.TextBox
import kotlin.math.min

internal fun shownRect(box: TextBox, measured: Size, page: Size): Rect {
    val top = min(box.y, page.height - measured.height).coerceAtLeast(0f)
    val left = if (box.width == null) min(box.x, page.width - measured.width).coerceAtLeast(0f) else box.x
    return Rect(left, top, left + measured.width, min(top + measured.height, page.height))
}
