package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.StrokeTransform
import com.violinsheet.core.ink.keepInside
import com.violinsheet.core.ink.pathInsideLasso
import com.violinsheet.core.ink.rectInsideLasso

// What every box-based path (tap select, eraser, lasso, frame, move, keep-inside) asks of a Symbol, answered by its
// kind's shape. Only a new SymbolShape adds a branch to each `when` here.

/** The kind of a held Symbol: every Symbol held is of a known kind (loaded filters the rest out). */
private fun kindOf(symbol: Symbol): SymbolKind = checkNotNull(SymbolKind.fromStored(symbol.kind)) { "unknown kind ${symbol.kind}" }

/** [symbol]'s box (what its frame and move limit surround) at [space] Page points per staff space. */
internal fun boxOf(symbol: Symbol, space: Float): Rect = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> kindOf(symbol).boxOnPage(symbol.x, symbol.y, symbol.scale, space)
    SymbolShape.Slur -> SlurShape.of(symbol, space).bounds
    SymbolShape.Hairpin -> HairpinShape.of(symbol, space).bounds
}

/** [symbol], a slur or a hairpin, as the shape its handle dots and catch read, at [space] Page points per staff space. */
internal fun endShapeOf(symbol: Symbol, space: Float): EndShape = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> error("a glyph has no ends: ${symbol.kind}")
    SymbolShape.Slur -> SlurShape.of(symbol, space)
    SymbolShape.Hairpin -> HairpinShape.of(symbol, space)
}

/** [symbol]'s box at its Page's Symbol scale in [space]. */
internal fun boxOf(symbol: Symbol, space: SymbolSpace): Rect = boxOf(symbol, space(symbol.pageIndex))

/**
 * Whether [point] touches [symbol], with a pen of [reach] Page points (each point of the eraser's path): a glyph by its
 * box, a slur by its drawn arch only, so the space under a long slur's arch stays free (#16 Q7), a hairpin by its lines
 * only (#17).
 */
internal fun touches(symbol: Symbol, point: Offset, reach: Float, space: SymbolSpace): Boolean = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> boxOf(symbol, space).inflate(reach).holds(point)
    SymbolShape.Slur -> SlurShape.of(symbol, space(symbol.pageIndex)).touches(point, reach)
    SymbolShape.Hairpin -> HairpinShape.of(symbol, space(symbol.pageIndex)).touches(point, reach)
}

/** Whether a tap at [point] with [reach] catches [symbol]: as [touches], and a hairpin's wedge too (#17). */
internal fun tapTouches(symbol: Symbol, point: Offset, reach: Float, space: SymbolSpace): Boolean =
    touches(symbol, point, reach, space) ||
        (kindOf(symbol).shape == SymbolShape.Hairpin && HairpinShape.of(symbol, space(symbol.pageIndex)).insideWedge(point))

/**
 * Whether [symbol] is wholly inside the lasso [loop] (Page points): a slur when both edges of its drawn arch are, a
 * hairpin when its lines are.
 */
internal fun insideLoop(symbol: Symbol, loop: List<Offset>, space: SymbolSpace): Boolean = when (kindOf(symbol).shape) {
    // The loop is kept within the Page, so a box touching the edge (pushed inside, #33) lies on the loop's edge:
    // [FIT_TOLERANCE] in from it, it is inside.
    SymbolShape.Glyph -> rectInsideLasso(boxOf(symbol, space).deflate(FIT_TOLERANCE), loop)
    SymbolShape.Slur -> {
        val shape = SlurShape.of(symbol, space(symbol.pageIndex))
        pathInsideLasso(shape.samples(), loop) && pathInsideLasso(shape.samples(shape.innerBend), loop)
    }
    SymbolShape.Hairpin -> pathInsideLasso(HairpinShape.of(symbol, space(symbol.pageIndex)).lines, loop)
}

/**
 * [symbol] after a move or resize [t]: a glyph's centre moves and its scale multiplies; a slur's or hairpin's two
 * endpoints move and its direction stays (its arch height or opening follows its length, its thickness the Page's
 * Symbol scale).
 */
internal fun transformed(symbol: Symbol, t: StrokeTransform): Symbol = when (kindOf(symbol).shape) {
    SymbolShape.Glyph -> {
        val centre = t.apply(Offset(symbol.x, symbol.y))
        symbol.copy(x = centre.x, y = centre.y, scale = symbol.scale * t.scale)
    }
    SymbolShape.Slur, SymbolShape.Hairpin -> {
        val start = t.apply(Offset(symbol.x, symbol.y))
        val end = t.apply(Offset(symbol.endX ?: symbol.x, symbol.endY ?: symbol.y))
        symbol.copy(x = start.x, y = start.y, endX = end.x, endY = end.y)
    }
}

/** How far (Page points) a box may stick out of its Page and still fit: the float error of a push. */
internal const val FIT_TOLERANCE = 0.01f

/**
 * [symbol] moved the least that puts its box inside [page] (Page points), at [space] Page points per staff space; itself
 * when its box is already inside. Where a Symbol is drawn, hit and dragged from (#33); its stored place never changes
 * until a move or resize saves this one.
 */
internal fun pushedInside(symbol: Symbol, page: Rect, space: Float): Symbol {
    val shift = keepInside(boxOf(symbol, space), page)
    return if (shift == Offset.Zero) symbol else transformed(symbol, StrokeTransform(translation = shift))
}

/**
 * Where [symbol] is drawn and hit on its Page of [pageSize] (Page points): [pushedInside] that Page. The one rule
 * SymbolLayer and SymbolEditing share, so a Symbol is never drawn in one place and hit in another.
 */
internal fun drawnOn(symbol: Symbol, pageSize: Size, space: SymbolSpace): Symbol =
    pushedInside(symbol, Rect(Offset.Zero, pageSize), space(symbol.pageIndex))

/** Whether this box is inside [page], give or take [tolerance] (Page points). */
internal fun Rect.fitsIn(page: Rect, tolerance: Float = FIT_TOLERANCE): Boolean =
    left >= page.left - tolerance && top >= page.top - tolerance &&
        right <= page.right + tolerance && bottom <= page.bottom + tolerance

/** Inclusive of the edges, unlike Rect.contains. */
internal fun Rect.holds(p: Offset) = p.x in left..right && p.y in top..bottom
