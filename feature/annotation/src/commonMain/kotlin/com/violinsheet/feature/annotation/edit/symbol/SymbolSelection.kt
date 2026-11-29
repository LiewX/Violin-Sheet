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
    /** One slur selected alone, as shown: its three handle dots and its curve catch the pen (#16 Q2, Q3). */
    val slur: SelectedSlur? = null,
    /** During a handle drag: the slur as it will be after the lift, drawn in place of the stored one. */
    val reshaped: Symbol? = null,
) {
    val single: Boolean get() = ids.size == 1
}

/** A slur selected alone, at its Page's Symbol scale [space] (Page points per staff space). */
data class SelectedSlur(val symbol: Symbol, val space: Float) {
    internal val shape: SlurShape get() = SlurShape.of(symbol, space)
}

/** The one slur of [symbols] when it is all they are, else null. */
internal fun slurOf(symbols: List<Symbol>, space: SymbolSpace): SelectedSlur? =
    symbols.singleOrNull()?.takeIf { SymbolKind.fromStored(it.kind)?.shape == SymbolShape.TwoEndpoint }
        ?.let { SelectedSlur(it, space(it.pageIndex)) }

/** This selection during a handle drag, with its slur shown as [slur]: the frame and dots follow it. */
internal fun SymbolSelection.reshapedTo(slur: Symbol, space: SymbolSpace): SymbolSelection =
    copy(frame = frameAround(listOf(slur), space), slur = SelectedSlur(slur, space(slur.pageIndex)), reshaped = slur)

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
        slur = slurOf(symbols, space),
    )

/** The Symbols of [symbols] on Page [pageIndex] that are wholly inside [loop] (Page points). */
internal fun symbolsInLoop(symbols: List<Symbol>, pageIndex: Int, loop: List<Offset>, space: SymbolSpace): List<Symbol> =
    symbols.filter { it.pageIndex == pageIndex && insideLoop(it, loop, space) }
