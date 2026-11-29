package com.violinsheet.core.pdf

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Render width for portrait Pages: ~2.7 px per pt on A4, so a 5 pt space is ~13 px and a 0.8 pt line ~2 px. */
internal const val DETECTION_WIDTH = 1600

/** Render width for landscape Pages, keeping their staff lines about as many pixels apart as on portrait ones. */
internal const val DETECTION_LANDSCAPE_WIDTH = 2200

/**
 * The staff space of Page [index] in Page points, or null when the Page has no reliable staff (see [staffSpace]).
 * [pageSize] is the Page's size in points (from [PdfDocument.pageSizes]).
 *
 * Renders the Page at a fixed size ([detectionSize]), so the result doesn't depend on the screen or layout; the render
 * runs where [PdfDocument.render] runs it, the pixel work on [Dispatchers.Default]. Takes ~0.2 s; throws what
 * [PdfDocument.render] throws.
 */
suspend fun PdfDocument.detectStaffSpace(index: Int, pageSize: Size): Float? {
    val size = detectionSize(pageSize) ?: return null
    val bitmap = render(index, size.width, size.height)
    return withContext(Dispatchers.Default) {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.readPixels(pixels)
        staffSpace(pixels, bitmap.width, bitmap.height, pxPerPt = bitmap.width / pageSize.width)
            ?.let { pixelsToPoints(it, bitmap.width, pageSize.width) }
    }
}

/** Pixel size to render a Page of [pageSize] (pt) at for detection: a fixed width, height by aspect. Null if empty. */
internal fun detectionSize(pageSize: Size): IntSize? {
    if (pageSize.width <= 0f || pageSize.height <= 0f) return null
    val width = if (pageSize.width > pageSize.height) DETECTION_LANDSCAPE_WIDTH else DETECTION_WIDTH
    return IntSize(width, (width * pageSize.height / pageSize.width).roundToInt().coerceAtLeast(1))
}

/** A length of [px] pixels on a render [renderWidth] px wide of a Page [pageWidth] points wide, in Page points. */
internal fun pixelsToPoints(px: Float, renderWidth: Int, pageWidth: Float): Float = px * pageWidth / renderWidth
