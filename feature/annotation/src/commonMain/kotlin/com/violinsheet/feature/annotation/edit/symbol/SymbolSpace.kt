package com.violinsheet.feature.annotation.edit.symbol

/**
 * A Page's Symbol scale: Page points per staff space that Symbols on Page `pageIndex` are drawn and hit at (their
 * glyph box in staff spaces × this × Symbol.scale).
 */
internal typealias SymbolSpace = (pageIndex: Int) -> Float

/**
 * The Symbol scale of Page [pageIndex]: its staff space in [pageSpaces] (Page points), or [STANDARD_STAFF_SPACE] when
 * unknown, times the Sheet's [sheetScale] (1 = 100%).
 */
internal fun symbolSpace(pageSpaces: Map<Int, Float>, sheetScale: Float, pageIndex: Int): Float =
    (pageSpaces[pageIndex] ?: STANDARD_STAFF_SPACE) * sheetScale
