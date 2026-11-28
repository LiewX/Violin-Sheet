package com.violinsheet.core.ink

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
