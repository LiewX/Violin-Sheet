package com.violinsheet.feature.annotation.edit.symbol

import kotlin.test.Test
import kotlin.test.assertEquals

/** The box each toolbar Symbol button fits (#32): the Dynamic group shares one size and one baseline. */
class ToolbarBoxTest {
    private val dynamics = SymbolGroup.Dynamic.kinds

    private fun near(expected: Float, actual: Float, what: String) =
        assertEquals(expected, actual, 1e-4f, what)

    @Test fun everyDynamicFitsOneSizeTheWidestGlyphsWidth() {
        val widest = dynamics.maxOf { it.box.width }
        val tallest = dynamics.maxOf { it.box.bottom } - dynamics.minOf { it.box.top }
        for (kind in dynamics) {
            near(widest, toolbarBox(kind).width, "$kind width")
            near(tallest, toolbarBox(kind).height, "$kind height")
        }
    }

    @Test fun everyDynamicSharesOneBaselineAndKeepsItsOwnHorizontalCentre() {
        val top = toolbarBox(SymbolKind.DynamicMP).top
        for (kind in dynamics) {
            near(top, toolbarBox(kind).top, "$kind top")
            near(kind.box.center.x, toolbarBox(kind).center.x, "$kind centre")
        }
    }

    @Test fun otherGroupsFitTheirOwnBox() {
        for (kind in SymbolKind.entries.filter { it.group != SymbolGroup.Dynamic && it.shape == SymbolShape.Glyph }) assertEquals(kind.box, toolbarBox(kind))
    }
}
