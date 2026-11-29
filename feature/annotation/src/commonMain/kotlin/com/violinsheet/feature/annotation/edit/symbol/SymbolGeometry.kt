package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.StrokeTransform
import com.violinsheet.core.ink.pathInsideLasso
import com.violinsheet.core.ink.rectInsideLasso

// What every box-based path (tap select, eraser, lasso, frame, move, keep-inside) asks of a Symbol, answered by its
// kind's shape. Only a new SymbolShape (a hairpin's, if it differs from a slur's) adds a branch to each `when` here.

/** The kind of a held Symbol: every Symbol held is of a known kind (loaded filters the rest out). */
private fun kindOf(symbol: Symbol): SymbolKind = checkNotNull(SymbolKind.fromStored(symbol.kind)) { "unknown kind ${symbol.kind}" }

/** [symbol]'s box (what its frame and move limit surround) at [space] Page points per staff space. */
internal fun boxOf(symbol: Symbol, space: Float): Rect = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> kindOf(symbol).boxOnPage(symbol.x, symbol.y, symbol.scale, space)
    SymbolShape.TwoEndpoint -> SlurShape.of(symbol, space).bounds
}

/** [symbol]'s box at its Page's Symbol scale in [space]. */
internal fun boxOf(symbol: Symbol, space: SymbolSpace): Rect = boxOf(symbol, space(symbol.pageIndex))

/**
 * Whether [point] touches [symbol], with a pen of [reach] Page points (a tap select, each point of the eraser's path):
 * a glyph by its box, a slur by its drawn arch only, so the space under a long slur's arch stays free (#16 Q7).
 */
internal fun touches(symbol: Symbol, point: Offset, reach: Float, space: SymbolSpace): Boolean = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> boxOf(symbol, space).inflate(reach).holds(point)
    SymbolShape.TwoEndpoint -> SlurShape.of(symbol, space(symbol.pageIndex)).touches(point, reach)
}

/** Whether [symbol] is wholly inside the lasso [loop] (Page points): a slur when both edges of its drawn arch are. */
internal fun insideLoop(symbol: Symbol, loop: List<Offset>, space: SymbolSpace): Boolean = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> rectInsideLasso(boxOf(symbol, space), loop)
    SymbolShape.TwoEndpoint -> {
        val shape = SlurShape.of(symbol, space(symbol.pageIndex))
        pathInsideLasso(shape.samples(), loop) && pathInsideLasso(shape.samples(shape.innerBend), loop)
    }
}

/**
 * [symbol] after a move or resize [t]: a glyph's centre moves and its scale multiplies; a slur's two endpoints move and
 * its direction stays (its arch height follows its length, its thickness the Page's Symbol scale).
 */
internal fun transformed(symbol: Symbol, t: StrokeTransform): Symbol = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> {
        val centre = t.apply(Offset(symbol.x, symbol.y))
        symbol.copy(x = centre.x, y = centre.y, scale = symbol.scale * t.scale)
    }
    SymbolShape.TwoEndpoint -> {
        val start = t.apply(Offset(symbol.x, symbol.y))
        val end = t.apply(Offset(symbol.endX ?: symbol.x, symbol.endY ?: symbol.y))
        symbol.copy(x = start.x, y = start.y, endX = end.x, endY = end.y)
    }
}

/** Inclusive of the edges, unlike Rect.contains. */
internal fun Rect.holds(p: Offset) = p.x in left..right && p.y in top..bottom
