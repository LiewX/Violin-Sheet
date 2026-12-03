package com.violinsheet.feature.annotation

import com.violinsheet.core.ink.DrawTool
import com.violinsheet.core.ink.EraseMode
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.Lasso
import com.violinsheet.core.ink.StrokeTool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InkToolsTest {
    private val black = 0xFF000000.toInt()
    private val blue = 0xFF1565C0.toInt()
    private val red = 0xFFC62828.toInt()
    private val brown = 0xFF6D4C41.toInt()
    private val yellow = HIGHLIGHTER_COLOURS[0].argb
    private val clear = 0x80123456.toInt()

    private val tools = InkTools(
        DrawTool(StrokeTool.Pen, blue, 1.5f),
        DrawTool(StrokeTool.Highlighter, yellow, 12f),
        Eraser(EraseMode.Stroke, 12f),
        palettes = Palettes(pen = listOf(black, blue, red)),
        sizes = SizePresets(pen = listOf(0.75f, 1.5f, 3f), highlighter = listOf(6f, 12f, 20f), eraser = listOf(4f, 12f, 30f)),
    )

    @Test fun currentIsTheToolsOwnAndThePenForSymbolCoverAndText() {
        assertEquals(tools.pen, tools.current(Tool.Pen))
        assertEquals(tools.highlighter, tools.current(Tool.Highlighter))
        assertEquals(tools.eraser, tools.current(Tool.Eraser))
        assertEquals(Lasso, tools.current(Tool.Lasso))
        for (tool in listOf(Tool.Symbol, Tool.Cover, Tool.Text)) assertEquals(tools.pen, tools.current(tool), "$tool")
    }

    @Test fun onlyPenHighlighterAndEraserHaveSizes() {
        assertEquals(tools.sizes.pen, tools.sizesOf(Tool.Pen))
        assertEquals(tools.sizes.highlighter, tools.sizesOf(Tool.Highlighter))
        assertEquals(tools.sizes.eraser, tools.sizesOf(Tool.Eraser))
        assertEquals(InkSettings.penSizes, sizesSetting(Tool.Pen))
        assertEquals(InkSettings.highlighterSizes, sizesSetting(Tool.Highlighter))
        assertEquals(InkSettings.eraserSizes, sizesSetting(Tool.Eraser))
        for (tool in listOf(Tool.Lasso, Tool.Symbol, Tool.Cover, Tool.Text)) {
            assertEquals(emptyList(), tools.sizesOf(tool), "$tool")
            assertNull(sizesSetting(tool), "$tool")
        }
    }

    @Test fun aToolWithoutAPaletteIsLeftAlone() {
        for (tool in listOf(Tool.Eraser, Tool.Lasso, Tool.Symbol, Tool.Cover, Tool.Text)) {
            assertEquals(tools, tools.withColourAdded(tool, brown), "$tool")
            assertEquals(tools, tools.withColourReplaced(tool, blue, brown), "$tool")
            assertEquals(tools, tools.withColourSaved(tool, Panel.AddColour, brown), "$tool")
            assertEquals(tools, tools.withColourSaved(tool, Panel.EditColour(blue), brown), "$tool")
        }
    }

    @Test fun aToolWithoutSizesIsLeftAlone() {
        for (tool in listOf(Tool.Lasso, Tool.Symbol, Tool.Cover, Tool.Text)) {
            assertEquals(tools, tools.withPreset(tool, 1, 0.5f), "$tool")
            assertEquals(tools to 1, tools.withPresetsSorted(tool, 1, from = 1.5f), "$tool")
        }
    }

    @Test fun addedColourGoesLastAndIsSelected() {
        val added = tools.withColourAdded(Tool.Pen, brown)
        assertEquals(listOf(black, blue, red, brown), added.palettes.pen)
        assertEquals(brown, added.pen.colour)
    }

    @Test fun addingAColourAlreadyInThePaletteSelectsItInstead() {
        val added = tools.withColourAdded(Tool.Pen, red)
        assertEquals(listOf(black, blue, red), added.palettes.pen)
        assertEquals(red, added.pen.colour)
    }

    @Test fun addingWorksOnTheGivenToolsPalette() {
        val added = tools.withColourAdded(Tool.Highlighter, clear)
        assertEquals(HIGHLIGHTER_COLOURS.map { it.argb } + clear, added.palettes.highlighter)
        assertEquals(clear, added.highlighter.colour)
        assertEquals(listOf(black, blue, red), added.palettes.pen)
        assertEquals(added, tools.withColourSaved(Tool.Highlighter, Panel.AddColour, clear))
    }

    @Test fun replacingWorksOnTheGivenToolsPalette() {
        val edited = tools.withColourReplaced(Tool.Highlighter, yellow, clear)
        assertEquals(listOf(clear) + HIGHLIGHTER_COLOURS.drop(1).map { it.argb }, edited.palettes.highlighter)
        assertEquals(clear, edited.highlighter.colour)
        assertEquals(tools.pen, edited.pen)
        assertEquals(tools.palettes.pen, edited.palettes.pen)
        assertEquals(edited, tools.withColourSaved(Tool.Highlighter, Panel.EditColour(yellow), clear))
    }

    @Test fun editedColourReplacesItsSwatchInPlaceAndStaysSelected() {
        val edited = tools.withColourReplaced(Tool.Pen, blue, brown)
        assertEquals(listOf(black, brown, red), edited.palettes.pen)
        assertEquals(brown, edited.pen.colour)
    }

    @Test fun editingAColourToMatchAnotherMergesThemIntoThatSwatch() {
        val edited = tools.withColourReplaced(Tool.Pen, blue, red)
        assertEquals(listOf(black, red), edited.palettes.pen)
        assertEquals(red, edited.pen.colour)
    }

    @Test fun savingAnUnchangedColourKeepsIt() {
        assertEquals(tools, tools.withColourReplaced(Tool.Pen, blue, blue))
        val one = tools.copy(palettes = Palettes(pen = listOf(blue)))
        assertEquals(one, one.withColourReplaced(Tool.Pen, blue, blue))
    }

    @Test fun savingFromTheSelectedColourEditsItAndNeverAddsOne() {
        val saved = tools.withColourSaved(Tool.Pen, Panel.EditColour(blue), brown)
        assertEquals(listOf(black, brown, red), saved.palettes.pen)
        assertEquals(brown, saved.pen.colour)
    }

    @Test fun savingFromAddColourAddsIt() {
        assertEquals(listOf(black, blue, red, brown), tools.withColourSaved(Tool.Pen, Panel.AddColour, brown).palettes.pen)
    }

    @Test fun tappingTheSelectedColourOpensItsEditPanelNotAnAddOne() {
        val panel = ToolPanelState()
        panel.toggle(Panel.EditColour(blue), blue)
        assertEquals(Panel.EditColour(blue), panel.open)
        assertEquals(blue, panel.draft)
        panel.toggle(Panel.EditColour(blue), blue) // tapped again: closes
        assertEquals(null, panel.open)
    }

    @Test fun editingAPresetMovesItAndTheSizeLiveWithoutSorting() {
        val edited = tools.withPreset(Tool.Pen, 1, 0.5f)
        assertEquals(listOf(0.75f, 0.5f, 3f), edited.sizes.pen)
        assertEquals(0.5f, edited.pen.size)
    }

    @Test fun releasedPresetsReSortAndTheSelectionFollowsTheEditedOne() {
        val (sorted, index) = tools.withPreset(Tool.Pen, 1, 0.5f).withPresetsSorted(Tool.Pen, 1, from = 1.5f)
        assertEquals(listOf(0.5f, 0.75f, 3f), sorted.sizes.pen)
        assertEquals(0, index)
        assertEquals(0.5f, sorted.pen.size)
    }

    @Test fun aPresetLetGoOnAnotherIsNudgedOneStepBackSoTheThreeStayApart() {
        // Small (0.75) dragged up onto large (3): one pen step (0.25) back down, and it is now the middle one.
        val (sorted, index) = tools.withPreset(Tool.Pen, 0, 3f).withPresetsSorted(Tool.Pen, 0, from = 0.75f)
        assertEquals(listOf(1.5f, 2.75f, 3f), sorted.sizes.pen)
        assertEquals(1, index)
        assertEquals(2.75f, sorted.pen.size)
    }

    @Test fun highlighterPresetsAreEditedLikeTheOthers() {
        val live = tools.withPreset(Tool.Highlighter, 0, 16f)
        assertEquals(listOf(16f, 12f, 20f), live.sizes.highlighter)
        val (sorted, index) = live.withPresetsSorted(Tool.Highlighter, 0, from = 6f)
        assertEquals(listOf(12f, 16f, 20f), sorted.sizes.highlighter)
        assertEquals(1, index)
        assertEquals(16f, sorted.highlighter.size)
        assertEquals(tools.pen, sorted.pen)
        assertEquals(tools.sizes.pen, sorted.sizes.pen)
    }

    @Test fun eraserPresetsAreEditedLikeTheOthers() {
        val (sorted, index) = tools.withPreset(Tool.Eraser, 2, 2f).withPresetsSorted(Tool.Eraser, 2, from = 30f)
        assertEquals(listOf(2f, 4f, 12f), sorted.sizes.eraser)
        assertEquals(0, index)
        assertEquals(2f, sorted.eraser.size)
    }
}
