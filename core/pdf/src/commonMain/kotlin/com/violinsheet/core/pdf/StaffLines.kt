package com.violinsheet.core.pdf

import kotlin.math.abs
import kotlin.math.max

/** Percentile of the grey levels taken as the paper level: most of a Page is paper, even on a dense one. */
internal const val PAPER_PERCENTILE = 0.9f

/** A pixel is ink when darker than this share of the paper level; works for white renders and greyish scans. */
internal const val DARK_SHARE = 0.6f

/** Vertical strips the Page is split into; narrow strips keep a ~1° scan skew to under 2 px of drift per strip. */
internal const val STRIPS = 16

/** Share of the width skipped on each side, where scans carry punch holes, shadows and edge noise. */
internal const val SIDE_MARGIN = 0.05f

/** A row is a line row when at least this share of a strip's width is ink; noteheads and stems don't reach it. */
internal const val LINE_ROW_SHARE = 0.5f

/** Staff lines are at most this thick in px, or [MAX_LINE_SHARE] of the gap; beams and solid blocks are thicker. */
internal const val MAX_LINE_PX = 4f

/**
 * Staff lines are at most this share of the gap thick (printed ones are ~0.15); the dense band of loosely spaced text
 * lines reaches ~0.4 of their pitch, so 0.4 let a double-spaced paragraph pass as staves.
 */
internal const val MAX_LINE_SHARE = 0.3f

/** Each of a staff's 4 gaps lies within this share of their mean; uneven ruled lines and text don't. */
internal const val GAP_TOLERANCE = 0.15f

/** Smallest and largest plausible staff space in Page points (a tiny ossia to a large-print part). */
internal const val MIN_SPACE_PT = 2f
internal const val MAX_SPACE_PT = 20f

/** Groups within this share of the median count as agreeing; an ossia or cue staff falls outside. */
internal const val AGREE_TOLERANCE = 0.1f

/** Agreeing groups needed, and the distinct strips they must come from, so a table or frame in one place fails. */
internal const val MIN_GROUPS = 3
internal const val MIN_STRIPS = 3

/** Share of all groups that must agree with the median, or the Page has no single staff size. */
internal const val MIN_AGREE_SHARE = 0.6f

/**
 * The staff space (distance between two staff lines, centre to centre) of a rendered Page, in pixels, or null when the
 * Page has no reliable staff (title page, blank Page, bad scan).
 *
 * [pixels] are ARGB, row by row, [width] × [height] (as from `ImageBitmap.readPixels`). [pxPerPt] is the render's pixels
 * per Page point; it only sets the plausible range of spaces ([MIN_SPACE_PT]..[MAX_SPACE_PT] points).
 *
 * Finds groups of 5 evenly spaced thin lines in each of [STRIPS] vertical strips, then returns the mean of the groups
 * that agree with the median, if enough of them agree across enough strips.
 */
fun staffSpace(pixels: IntArray, width: Int, height: Int, pxPerPt: Float): Float? {
    if (width <= 0 || height <= 0) return null
    require(pixels.size >= width * height) { "${pixels.size} pixels for $width × $height" }
    val grey = greyLevels(pixels, width * height)
    val dark = paperLevel(grey) * DARK_SHARE
    val gaps = MIN_SPACE_PT * pxPerPt..MAX_SPACE_PT * pxPerPt
    val left = (width * SIDE_MARGIN).toInt()
    val stripWidth = (width - 2 * left) / STRIPS.toFloat()
    if (stripWidth < 1f) return null
    val groups = mutableListOf<Group>()
    for (strip in 0 until STRIPS) {
        val from = left + (strip * stripWidth).toInt()
        val to = left + ((strip + 1) * stripWidth).toInt()
        val lines = linesIn(grey, width, height, from, to, dark)
        spacesIn(lines, gaps).mapTo(groups) { Group(it, strip) }
    }
    return estimate(groups)
}

private class Line(val centre: Float, val thickness: Int)

private class Group(val space: Float, val strip: Int)

/** Grey level (0..255) of each pixel, by the usual luma weights. */
private fun greyLevels(pixels: IntArray, count: Int): ByteArray = ByteArray(count) { i ->
    val p = pixels[i]
    val r = (p shr 16) and 0xFF
    val g = (p shr 8) and 0xFF
    val b = p and 0xFF
    ((r * 299 + g * 587 + b * 114) / 1000).toByte()
}

private fun paperLevel(grey: ByteArray): Int {
    val histogram = IntArray(256)
    for (level in grey) histogram[level.toInt() and 0xFF]++
    val rank = (grey.size * PAPER_PERCENTILE).toLong()
    var seen = 0L
    for (level in 0..255) {
        seen += histogram[level]
        if (seen > rank) return level
    }
    return 255
}

/** Horizontal lines in columns [from] until [to]: runs of rows that are mostly ink. */
private fun linesIn(grey: ByteArray, width: Int, height: Int, from: Int, to: Int, dark: Float): List<Line> {
    val needed = (to - from) * LINE_ROW_SHARE
    val lines = mutableListOf<Line>()
    var runStart = -1
    for (y in 0..height) {
        val isLine = y < height && run {
            var ink = 0
            val row = y * width
            for (x in from until to) if ((grey[row + x].toInt() and 0xFF) < dark) ink++
            ink >= needed
        }
        if (isLine && runStart < 0) runStart = y
        if (!isLine && runStart >= 0) {
            lines += Line(centre = (runStart + y - 1) / 2f, thickness = y - runStart)
            runStart = -1
        }
    }
    return lines
}

/** Staff spaces of the non-overlapping 5-line groups among [lines] whose mean gap lies in [gaps]. */
private fun spacesIn(lines: List<Line>, gaps: ClosedFloatingPointRange<Float>): List<Float> {
    val spaces = mutableListOf<Float>()
    var i = 0
    while (i + 4 < lines.size) {
        val space = groupSpace(lines, i, gaps)
        if (space != null) {
            spaces += space
            i += 5
        } else {
            i++
        }
    }
    return spaces
}

private fun groupSpace(lines: List<Line>, first: Int, gaps: ClosedFloatingPointRange<Float>): Float? {
    val space = (lines[first + 4].centre - lines[first].centre) / 4
    if (space !in gaps) return null
    val maxThickness = max(MAX_LINE_PX, MAX_LINE_SHARE * space)
    for (k in 0 until 5) if (lines[first + k].thickness > maxThickness) return null
    for (k in 0 until 4) {
        val gap = lines[first + k + 1].centre - lines[first + k].centre
        if (abs(gap - space) > GAP_TOLERANCE * space) return null
    }
    return space
}

private fun estimate(groups: List<Group>): Float? {
    if (groups.size < MIN_GROUPS) return null
    val sorted = groups.map { it.space }.sorted()
    val median = sorted[sorted.size / 2]
    val agreeing = groups.filter { abs(it.space - median) <= AGREE_TOLERANCE * median }
    if (agreeing.size < MIN_GROUPS) return null
    if (agreeing.distinctBy { it.strip }.size < MIN_STRIPS) return null
    if (agreeing.size < MIN_AGREE_SHARE * groups.size) return null
    return agreeing.map { it.space }.average().toFloat()
}
