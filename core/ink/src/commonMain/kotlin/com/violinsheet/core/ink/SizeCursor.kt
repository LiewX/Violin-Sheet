package com.violinsheet.core.ink

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as Outline

/**
 * The radius in screen pixels of the circle shown under a hovering pen: the width the tool would draw, or the eraser's
 * diameter, at [pageScale] (screen pixels per Page point). Null for the Lasso, which has no size.
 */
fun sizeCursorRadius(tool: InkTool, eraser: Eraser, eraseHeld: Boolean, pageScale: Float): Float? =
    when (val chosen = toolForGesture(tool, eraser, eraseHeld)) {
        is DrawTool -> chosen.size / 2 * pageScale
        is Eraser -> chosen.size / 2 * pageScale
        Lasso -> null
    }

fun DrawScope.drawSizeCircle(center: Offset, radius: Float) {
    drawCircle(Color.White, radius, center, style = Outline(width = 3f))
    drawCircle(Color.DarkGray, radius, center, style = Outline(width = 1.5f))
}
