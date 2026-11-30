package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.StrokeTransform

/**
 * The selected Symbols [ids], all on Page [pageIndex]: their [frame] (the union of their glyph boxes, unturned) and,
 * during a move or resize, the [preview] transform not yet baked in. Ids come from the app's shared id generator, so
 * Covers (#18) can join the same set (renamed EditSelection then).
 */
data class SymbolSelection(
    val pageIndex: Int,
    val ids: Set<Long>,
    val frame: SelectionFrame,
    val preview: StrokeTransform?,
    /** It can be resized from a corner, and corner handles are drawn: one glyph Symbol (a slur has none, #16 Q5). */
    val resizable: Boolean = ids.size == 1,
    /**
     * One slur or hairpin selected alone, as shown: its handle dots (a slur's three, a hairpin's two ends) and its line
     * catch the pen (#16 Q2, Q3; #17).
     */
    val ends: SelectedEnds? = null,
    /** During a handle drag: the slur or hairpin as it will be after the lift, drawn in place of the stored one. */
    val reshaped: Symbol? = null,
) {
    val single: Boolean get() = ids.size == 1
}

/** A slur or hairpin selected alone, at its Page's Symbol scale [space] (Page points per staff space). */
data class SelectedEnds(val symbol: Symbol, val space: Float) {
    internal val shape: EndShape get() = endShapeOf(symbol, space)
}

/** The one slur or hairpin of [symbols] when it is all they are, else null. */
internal fun endsOf(symbols: List<Symbol>, space: SymbolSpace): SelectedEnds? =
    symbols.singleOrNull()?.takeIf { SymbolKind.fromStored(it.kind).let { kind -> kind != null && kind.shape != SymbolShape.Glyph } }
        ?.let { SelectedEnds(it, space(it.pageIndex)) }

/** This selection during a handle drag, with its slur or hairpin shown as [shown]: the frame and dots follow it. */
internal fun SymbolSelection.reshapedTo(shown: Symbol, space: SymbolSpace): SymbolSelection =
    copy(frame = frameAround(listOf(shown), space), ends = SelectedEnds(shown, space(shown.pageIndex)), reshaped = shown)

/** The union of the boxes of [symbols], which must not be empty. */
internal fun boxAround(symbols: List<Symbol>, space: SymbolSpace): Rect = symbols.map { boxOf(it, space) }.reduce { a, b ->
    Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom))
}

/** The unturned frame around [symbols] (not empty). */
internal fun frameAround(symbols: List<Symbol>, space: SymbolSpace): SelectionFrame {
    val box = boxAround(symbols, space)
    return SelectionFrame(box.center, box.size / 2f, 0f)
}

/** [symbols] selected, all on the first one's Page; [symbols] must not be empty. */
internal fun selectionOf(symbols: List<Symbol>, space: SymbolSpace): SymbolSelection =
    SymbolSelection(
        symbols.first().pageIndex, symbols.mapTo(LinkedHashSet()) { it.id }, frameAround(symbols, space), null,
        resizable = symbols.size == 1 && SymbolKind.fromStored(symbols.first().kind)?.shape == SymbolShape.Glyph,
        ends = endsOf(symbols, space),
    )

/** The Symbols of [symbols] on Page [pageIndex] that are wholly inside [loop] (Page points). */
internal fun symbolsInLoop(symbols: List<Symbol>, pageIndex: Int, loop: List<Offset>, space: SymbolSpace): List<Symbol> =
    symbols.filter { it.pageIndex == pageIndex && insideLoop(it, loop, space) }
