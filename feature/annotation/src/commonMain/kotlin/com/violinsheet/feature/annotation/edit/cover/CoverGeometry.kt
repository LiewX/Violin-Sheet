package com.violinsheet.feature.annotation.edit.cover

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.StrokeTransform
import com.violinsheet.core.ink.pathInsideLasso
import com.violinsheet.core.ink.rectInsideLasso
import com.violinsheet.feature.annotation.edit.symbol.FIT_TOLERANCE
import com.violinsheet.feature.annotation.edit.symbol.HairpinShape
import com.violinsheet.feature.annotation.edit.symbol.SlurShape
import com.violinsheet.feature.annotation.edit.symbol.SymbolKind
import com.violinsheet.feature.annotation.edit.symbol.SymbolShape
import com.violinsheet.feature.annotation.edit.symbol.SymbolSpace
import com.violinsheet.feature.annotation.edit.symbol.boxOf

internal const val COVER_MIN_SIDE = 2f

internal const val PAPER_WHITE = 0xFFFFFFFF.toInt()

internal val Cover.rect: Rect get() = Rect(left, top, right, bottom)

internal fun Cover.transformed(transform: StrokeTransform): Cover {
    val a = transform.apply(Offset(left, top))
    val b = transform.apply(Offset(right, bottom))
    return copy(left = minOf(a.x, b.x), top = minOf(a.y, b.y), right = maxOf(a.x, b.x), bottom = maxOf(a.y, b.y))
}

internal fun resizedCover(cover: Cover, corner: Int, penMove: Offset, page: Rect, minSide: Float = COVER_MIN_SIDE): Cover {
    val (left, right) = if (corner == 0 || corner == 3) {
        maxOf(minOf(cover.left + penMove.x, cover.right - minSide), page.left) to cover.right
    } else {
        cover.left to minOf(maxOf(cover.right + penMove.x, cover.left + minSide), page.right)
    }
    val (top, bottom) = if (corner == 0 || corner == 1) {
        maxOf(minOf(cover.top + penMove.y, cover.bottom - minSide), page.top) to cover.bottom
    } else {
        cover.top to minOf(maxOf(cover.bottom + penMove.y, cover.top + minSide), page.bottom)
    }
    return cover.copy(left = left, top = top, right = right, bottom = bottom)
}

internal fun dragRect(from: Offset, to: Offset, page: Rect): Rect = Rect(
    minOf(from.x, to.x).coerceIn(page.left, page.right),
    minOf(from.y, to.y).coerceIn(page.top, page.bottom),
    maxOf(from.x, to.x).coerceIn(page.left, page.right),
    maxOf(from.y, to.y).coerceIn(page.top, page.bottom),
)

internal fun withMinSide(rect: Rect, page: Rect, minSide: Float = COVER_MIN_SIDE): Rect {
    val (left, right) = grown(rect.left, rect.right, page.left, page.right, minSide)
    val (top, bottom) = grown(rect.top, rect.bottom, page.top, page.bottom, minSide)
    return Rect(left, top, right, bottom)
}

private fun grown(start: Float, end: Float, min: Float, max: Float, side: Float): Pair<Float, Float> {
    if (end - start >= side) return start to end
    val length = minOf(side, max - min)
    val from = ((start + end) / 2f - length / 2f).coerceIn(min, max - length)
    return from to from + length
}

internal fun symbolTouchesRect(symbol: Symbol, rect: Rect, space: SymbolSpace): Boolean =
    when (SymbolKind.fromStored(symbol.kind)?.shape) {
        null -> false
        SymbolShape.Glyph -> boxOf(symbol, space).let { box ->
            box.left <= rect.right && rect.left <= box.right && box.top <= rect.bottom && rect.top <= box.bottom
        }
        SymbolShape.Slur -> SlurShape.of(symbol, space(symbol.pageIndex)).let { slur ->
            val reach = rect.inflate(slur.endThickness / 2)
            polylineMeets(slur.samples(), reach) || polylineMeets(slur.samples(slur.innerBend), reach)
        }
        SymbolShape.Hairpin -> HairpinShape.of(symbol, space(symbol.pageIndex)).let { hairpin ->
            polylineMeets(hairpin.lines, rect.inflate(hairpin.thickness / 2))
        }
    }

private fun polylineMeets(points: List<Offset>, rect: Rect): Boolean =
    points.zipWithNext().any { (a, b) -> segmentMeets(a, b, rect) }

private fun segmentMeets(a: Offset, b: Offset, rect: Rect): Boolean {
    val d = b - a
    var enter = 0f
    var leave = 1f
    for ((p, q) in listOf(-d.x to a.x - rect.left, d.x to rect.right - a.x, -d.y to a.y - rect.top, d.y to rect.bottom - a.y)) {
        if (p == 0f) {
            if (q < 0f) return false
            continue
        }
        val t = q / p
        if (p < 0f) enter = maxOf(enter, t) else leave = minOf(leave, t)
        if (enter > leave) return false
    }
    return true
}

internal fun coversInLoop(covers: List<Cover>, pageIndex: Int, loop: List<Offset>): List<Cover> =
    covers.filter { cover ->
        val rect = cover.rect.deflate(FIT_TOLERANCE)
        cover.pageIndex == pageIndex && (rectInsideLasso(rect, loop) || goesAroundItsStart(rect, loop))
    }

private const val AROUND_GRID = 16
private const val AROUND_SHARE = 0.75f

private fun goesAroundItsStart(rect: Rect, loop: List<Offset>): Boolean {
    if (loop.isEmpty() || !rect.contains(loop.first())) return false
    val rest = loop.dropWhile(rect::contains).dropLastWhile(rect::contains)
    val passesEverySide = rest.any { it.x < rect.left } && rest.any { it.x > rect.right } &&
        rest.any { it.y < rect.top } && rest.any { it.y > rect.bottom }
    if (!passesEverySide) return false
    // Not all of it: a loop closed from another side than it left by cuts a corner off the Cover.
    val held = (0 until AROUND_GRID * AROUND_GRID).count { i ->
        val x = rect.left + rect.width * (i % AROUND_GRID + 0.5f) / AROUND_GRID
        val y = rect.top + rect.height * (i / AROUND_GRID + 0.5f) / AROUND_GRID
        pathInsideLasso(listOf(Offset(x, y)), rest)
    }
    return held >= AROUND_SHARE * AROUND_GRID * AROUND_GRID
}

internal fun coverAt(covers: List<Cover>, pageIndex: Int, point: Offset, reach: Float): Cover? =
    coversAt(covers, pageIndex, point, reach).firstOrNull()

internal fun coversAt(covers: List<Cover>, pageIndex: Int, point: Offset, reach: Float): List<Cover> =
    covers.filter { cover ->
        val r = cover.rect.inflate(reach)
        cover.pageIndex == pageIndex && point.x in r.left..r.right && point.y in r.top..r.bottom
    }.sortedByDescending { it.id }
