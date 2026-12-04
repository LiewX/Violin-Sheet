package com.violinsheet.feature.viewer

import androidx.compose.ui.geometry.Rect

internal fun keyboardLift(line: Rect, toolbarTop: Float, viewportTop: Float, margin: Float, imeHeight: Float): Float {
    if (imeHeight <= 0f) return 0f
    val toShowBottom = line.bottom - (toolbarTop - margin)
    if (toShowBottom <= 0f) return 0f
    val toKeepTop = line.top - (viewportTop + margin)
    return minOf(toShowBottom, toKeepTop).coerceAtLeast(0f)
}
