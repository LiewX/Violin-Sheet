package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.drawText
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.ink.PagePlacement

@Composable
internal fun TextLayer(
    placements: List<PagePlacement>,
    boxes: List<TextBox>,
    typingId: Long?,
    layouts: TextLayouts,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        for (box in boxes) {
            if (box.id == typingId) continue
            val page = placements.firstOrNull { it.pageIndex == box.pageIndex } ?: continue
            val layout = layouts.layout(box, page.pageSize.width)
            val shown = shownRect(box, layouts.measuredSize(layout), page.pageSize)
            val screen = page.screenRect
            val topLeft = page.toScreen(shown.topLeft)
            val k = page.scale / LAYOUT_PX_PER_POINT
            clipRect(screen.left, screen.top, screen.right, screen.bottom) {
                translate(topLeft.x, topLeft.y) {
                    scale(k, k, pivot = Offset.Zero) {
                        drawText(layout, color = Color(box.colour))
                    }
                }
            }
        }
    }
}
