package com.violinsheet.core.pdf

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val PAPER_WHITE = 0xFFFFFFFF.toInt()

internal const val SAMPLE_PX_PER_PT = 4f

// A Page-sized Cover renders below SAMPLE_PX_PER_PT, so its box stays this small.
internal const val SAMPLE_MAX_PIXELS = 4_000_000f

internal const val BAND_INNER = 1f
internal const val BAND_OUTER = 4f

suspend fun PdfDocument.samplePaper(index: Int, pageSize: Size, rect: Rect): Int {
    val box = sampleBox(pageSize, rect) ?: return PAPER_WHITE
    val bitmap = render(index, box.pageWidth, box.pageHeight, box.area)
    return withContext(Dispatchers.Default) {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.readPixels(pixels)
        paperColour(pixels, bitmap.width, bitmap.height, box.inner)
    }
}

internal class SampleBox(val pageWidth: Int, val pageHeight: Int, val area: IntRect, val inner: IntRect)

internal fun sampleBox(pageSize: Size, rect: Rect): SampleBox? {
    if (pageSize.width <= 0f || pageSize.height <= 0f) return null
    val outer = rect.inflate(BAND_OUTER).intersect(Rect(0f, 0f, pageSize.width, pageSize.height))
    if (outer.width <= 0f || outer.height <= 0f) return null
    val scale = min(SAMPLE_PX_PER_PT, sqrt(SAMPLE_MAX_PIXELS / (outer.width * outer.height)))
    val pageWidth = ceil(pageSize.width * scale).toInt().coerceAtLeast(1)
    val pageHeight = ceil(pageSize.height * scale).toInt().coerceAtLeast(1)
    val area = IntRect(
        floor(outer.left * scale).toInt().coerceIn(0, pageWidth - 1),
        floor(outer.top * scale).toInt().coerceIn(0, pageHeight - 1),
        ceil(outer.right * scale).toInt().coerceIn(1, pageWidth),
        ceil(outer.bottom * scale).toInt().coerceIn(1, pageHeight),
    )
    val skip = rect.inflate(BAND_INNER)
    val inner = IntRect(
        (skip.left * scale).roundToInt() - area.left,
        (skip.top * scale).roundToInt() - area.top,
        (skip.right * scale).roundToInt() - area.left,
        (skip.bottom * scale).roundToInt() - area.top,
    )
    return SampleBox(pageWidth, pageHeight, area, inner)
}

internal fun paperColour(pixels: IntArray, width: Int, height: Int, inner: IntRect): Int {
    val counts = IntArray(1 shl 15)
    var best = -1
    forEachOutside(pixels, width, height, inner) { argb ->
        val key = bucket(argb)
        counts[key]++
        if (best < 0 || counts[key] > counts[best] || (counts[key] == counts[best] && brightness(key) > brightness(best))) best = key
    }
    if (best < 0) return PAPER_WHITE
    var r = 0L
    var g = 0L
    var b = 0L
    var n = 0L
    forEachOutside(pixels, width, height, inner) { argb ->
        if (near(bucket(argb), best)) {
            r += (argb shr 16) and 0xFF
            g += (argb shr 8) and 0xFF
            b += argb and 0xFF
            n++
        }
    }
    fun mean(sum: Long) = ((sum + n / 2) / n).toInt()
    return (0xFF shl 24) or (mean(r) shl 16) or (mean(g) shl 8) or mean(b)
}

private inline fun forEachOutside(pixels: IntArray, width: Int, height: Int, inner: IntRect, action: (Int) -> Unit) {
    for (y in 0 until height) {
        val rowInside = y >= inner.top && y < inner.bottom
        for (x in 0 until width) {
            if (rowInside && x >= inner.left && x < inner.right) continue
            action(pixels[y * width + x])
        }
    }
}

private fun bucket(argb: Int) = (((argb shr 19) and 0x1F) shl 10) or (((argb shr 11) and 0x1F) shl 5) or ((argb shr 3) and 0x1F)

private fun brightness(key: Int) = (key shr 10) + ((key shr 5) and 0x1F) + (key and 0x1F)

private fun near(a: Int, b: Int): Boolean {
    for (shift in intArrayOf(10, 5, 0)) {
        val d = ((a shr shift) and 0x1F) - ((b shr shift) and 0x1F)
        if (d < -1 || d > 1) return false
    }
    return true
}
