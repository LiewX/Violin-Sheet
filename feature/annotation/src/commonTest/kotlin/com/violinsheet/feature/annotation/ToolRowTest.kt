package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import com.violinsheet.core.ink.Selection
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.feature.annotation.edit.EditSelection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ToolRowTest {
    private val states = Tool.entries.flatMap { tool -> Target.entries.map { ToolState(tool, it) } }

    @Test fun theEraserAndLassoAlwaysShowTheSameTargetAndTheOthersNone() {
        for (state in states) {
            for (tool in Tool.entries) {
                if (tool == Tool.Eraser || tool == Tool.Lasso) {
                    assertEquals(state.target, state.badgeOf(tool), "$tool in $state")
                } else {
                    assertNull(state.badgeOf(tool), "$tool in $state")
                }
            }
        }
    }

    @Test fun theBadgeFollowsTheDrawingTool() {
        assertEquals(Target.Symbols, ToolState().picked(Tool.Cover).badgeOf(Tool.Eraser))
        assertEquals(Target.Ink, ToolState().picked(Tool.Cover).picked(Tool.Highlighter).badgeOf(Tool.Lasso))
    }

    @Test fun theNextTargetStepsFromInkToSymbolsToAllAndBack() {
        assertEquals(Target.Symbols, nextTarget(Target.Ink))
        assertEquals(Target.All, nextTarget(Target.Symbols))
        assertEquals(Target.Ink, nextTarget(Target.All))
    }

    @Test fun theBadgeNamesAllAfterADrawingTool() {
        val onAll = ToolState(Tool.Lasso, Target.All)
        for (tool in Tool.entries) assertEquals(Target.All, onAll.picked(tool).badgeOf(Tool.Eraser), "$tool")
    }

    @Test fun onlyTappingTheSelectedEraserOrLassoAgainStepsTheTarget() {
        for (state in states) for (tapped in Tool.entries) {
            val again = tapped == state.tool && (tapped == Tool.Eraser || tapped == Tool.Lasso)
            val expected = if (again) ToolState(tapped, nextTarget(state.target)) else state.picked(tapped)
            assertEquals(expected, state.tapped(tapped), "$tapped in $state")
        }
    }

    @Test fun theTargetIsDescribedByNameAndWithSelectedWhenTheToolIs() {
        assertEquals("Target: Ink", targetDescription(Target.Ink, selected = false))
        assertEquals("Target: Symbols", targetDescription(Target.Symbols, selected = false))
        assertEquals("Selected, Target: Ink", targetDescription(Target.Ink, selected = true))
        assertEquals("Selected, Target: Symbols", targetDescription(Target.Symbols, selected = true))
        assertEquals("Target: All", targetDescription(Target.All, selected = false))
        assertEquals("Selected, Target: All", targetDescription(Target.All, selected = true))
    }

    @Test fun thePaletteIsAsWideAsItsSwatchesAfterPixelRounding() {
        val tablet = Density(340 / 160f)
        assertEquals(3 * 85 + 2 * 9, tablet.paletteWidthPx(3))
        assertEquals(5 * 85 + 4 * 9, tablet.paletteWidthPx())
        with(tablet) { for (n in 1..5) assertEquals(paletteWidthPx(n), paletteWidthPx(n).toDp().roundToPx()) }
    }

    @Test fun theLassoSlotEnablesWhatFitsTheSelectionAndTarget() {
        val frame = SelectionFrame(Offset(50f, 50f), Size(10f, 10f), 0f)
        val ink = Selection(0, listOf(1), frame, null)
        val symbol = EditSelection(0, setOf(1), frame, null)
        val cover = EditSelection(0, emptySet(), frame, null, coverIds = setOf(2))
        val both = symbol.copy(coverIds = setOf(2))
        val onInk = ToolState(Tool.Lasso, Target.Ink)
        val onSymbols = ToolState(Tool.Lasso, Target.Symbols)
        val onAll = ToolState(Tool.Lasso, Target.All)
        val deleteOnly = LassoEnabled(delete = true)
        val text = setOf(3L)
        for (canPaste in listOf(false, true)) {
            fun check(expected: LassoEnabled, state: ToolState, selection: Selection?, edit: EditSelection?, textIds: Set<Long> = emptySet()) =
                assertEquals(
                    expected.copy(paste = canPaste), lassoEnabled(state, selection, edit, textIds, canPaste), "$state, $selection, $edit, $textIds",
                )
            for (state in listOf(onInk, onSymbols, onAll)) check(deleteOnly, state, null, null, text)
            check(LassoEnabled(delete = true, copy = true), onAll, ink, null)
            check(LassoEnabled(delete = true, copy = true, recolour = true), onAll, null, symbol)
            check(LassoEnabled(delete = true, copy = true), onAll, null, cover)
            check(LassoEnabled(delete = true, copy = true, recolour = true), onAll, null, both)
            check(deleteOnly, onAll, ink, symbol)
            check(deleteOnly, onAll, ink, both, text)
            check(deleteOnly, onAll, null, symbol, text)
            check(deleteOnly, onAll, ink, null, text)
            check(LassoEnabled(), onAll, null, null)
            check(LassoEnabled(), onInk, null, null)
            check(LassoEnabled(), onSymbols, null, null)
            check(LassoEnabled(delete = true, copy = true), onInk, ink, null)
            check(LassoEnabled(delete = true, copy = true, recolour = true), onSymbols, null, symbol)
            check(LassoEnabled(delete = true, copy = true, recolour = true), onSymbols, null, both)
            check(LassoEnabled(delete = true, copy = true), onSymbols, null, cover)
            check(deleteOnly, onSymbols, ink, null)
            for (edit in listOf(symbol, cover, both)) check(deleteOnly, onInk, null, edit)
        }
    }
}
