package com.violinsheet.feature.annotation

import kotlin.test.Test
import kotlin.test.assertEquals

class LayersTest {
    private val ink = setOf(Layer.Ink)
    private val edit = setOf(Layer.Edit)
    private val text = setOf(Layer.Text)
    private val both = setOf(Layer.Ink, Layer.Edit)
    private val everything = Layer.entries.toSet()

    private fun used(tool: Tool, target: Target, side: Boolean = false) = ToolState(tool, target).usedLayers(side)

    @Test fun maskRoundTrips() {
        for (mask in 0..7) assertEquals(mask, LayerSwitches.fromMask(mask).mask)
        assertEquals(setOf(Layer.Ink, Layer.Text), LayerSwitches.fromMask(5).hidden)
        assertEquals(1, LayerSwitches(ink).mask)
        assertEquals(2, LayerSwitches(edit).mask)
        assertEquals(4, LayerSwitches(text).mask)
    }

    @Test fun penAndHighlighterUseInk() {
        for (tool in listOf(Tool.Pen, Tool.Highlighter)) {
            assertEquals(ink, used(tool, Target.Ink), "$tool")
            assertEquals(ink, used(tool, Target.All), "$tool")
        }
    }

    @Test fun symbolAndCoverUseEdit() {
        for (tool in listOf(Tool.Symbol, Tool.Cover)) {
            assertEquals(edit, used(tool, Target.Symbols), "$tool")
            assertEquals(edit, used(tool, Target.All), "$tool")
        }
    }

    @Test fun textToolUsesTextWhateverTheTarget() {
        for (target in Target.entries) for (side in listOf(false, true)) assertEquals(text, used(Tool.Text, target, side), "$target $side")
    }

    @Test fun eraserUsesItsTargetAndNeverText() {
        assertEquals(ink, used(Tool.Eraser, Target.Ink))
        assertEquals(edit, used(Tool.Eraser, Target.Symbols))
        assertEquals(both, used(Tool.Eraser, Target.All))
    }

    @Test fun lassoOnAllUsesEveryLayer() {
        assertEquals(ink, used(Tool.Lasso, Target.Ink))
        assertEquals(edit, used(Tool.Lasso, Target.Symbols))
        assertEquals(everything, used(Tool.Lasso, Target.All))
    }

    @Test fun theSideButtonAddsTheEraserLayersOfTheTarget() {
        assertEquals(both, used(Tool.Pen, Target.All, side = true))
        assertEquals(both, used(Tool.Symbol, Target.All, side = true))
        assertEquals(ink, used(Tool.Pen, Target.Ink, side = true))
        assertEquals(edit, used(Tool.Cover, Target.Symbols, side = true))
        assertEquals(both, used(Tool.Eraser, Target.All, side = true))
        assertEquals(everything, used(Tool.Lasso, Target.All, side = true))
    }

    @Test fun selectedLayersFollowTheSelections() {
        assertEquals(emptySet(), selectedLayers(null, null, emptySet(), null, null))
        assertEquals(text, selectedLayers(null, null, setOf(1L), null, null))
        assertEquals(text, selectedLayers(null, null, emptySet(), 2L, null))
        assertEquals(text, selectedLayers(null, null, emptySet(), null, 3L))
    }

    @Test fun layerViewTruthTable() {
        val off = LayerSwitches(text)
        fun view(pending: Set<Layer>, used: Set<Layer>, selected: Set<Layer>) =
            layerView(Layer.Text, off, pending, used, selected)
        assertEquals(LayerView.Shown, layerView(Layer.Text, LayerSwitches(), text, text, text))
        assertEquals(LayerView.OutOfView, view(emptySet(), emptySet(), emptySet()))
        assertEquals(LayerView.SeeThrough, view(emptySet(), text, emptySet()))
        assertEquals(LayerView.OutOfView, view(text, text, emptySet()))
        assertEquals(LayerView.SeeThrough, view(text, text, text))
        assertEquals(LayerView.SeeThrough, view(text, emptySet(), text))
        assertEquals(LayerView.OutOfView, view(emptySet(), ink, emptySet()))
    }

    private fun after(tool: Tool, target: Target, layer: Layer, vararg hidden: Layer) =
        targetAfterHiding(tool, target, layer, hidden.toSet() + layer)

    @Test fun eraserAndLassoOnInkMoveToSymbols() {
        for (tool in listOf(Tool.Eraser, Tool.Lasso)) {
            assertEquals(Target.Symbols, after(tool, Target.Ink, Layer.Ink), "$tool")
            assertEquals(Target.Ink, after(tool, Target.Ink, Layer.Ink, Layer.Edit), "$tool: Edit off too")
        }
    }

    @Test fun eraserAndLassoOnSymbolsMoveToInk() {
        for (tool in listOf(Tool.Eraser, Tool.Lasso)) {
            assertEquals(Target.Ink, after(tool, Target.Symbols, Layer.Edit), "$tool")
            assertEquals(Target.Symbols, after(tool, Target.Symbols, Layer.Edit, Layer.Ink), "$tool: Ink off too")
        }
    }

    @Test fun eraserOnAllMovesToTheLayerStillOn() {
        assertEquals(Target.Symbols, after(Tool.Eraser, Target.All, Layer.Ink))
        assertEquals(Target.Ink, after(Tool.Eraser, Target.All, Layer.Edit))
        assertEquals(Target.All, after(Tool.Eraser, Target.All, Layer.Text))
        assertEquals(Target.All, after(Tool.Eraser, Target.All, Layer.Ink, Layer.Edit))
    }

    @Test fun lassoOnAllMovesToTheLayerStillOnAndStaysWhenOnlyTextGoes() {
        assertEquals(Target.Symbols, after(Tool.Lasso, Target.All, Layer.Ink))
        assertEquals(Target.Ink, after(Tool.Lasso, Target.All, Layer.Edit))
        assertEquals(Target.All, after(Tool.Lasso, Target.All, Layer.Text))
    }

    @Test fun penAndHighlighterStayWithInkOffAndLeaveEditOnAll() {
        for (tool in listOf(Tool.Pen, Tool.Highlighter)) {
            assertEquals(Target.Ink, after(tool, Target.Ink, Layer.Ink), "$tool")
            assertEquals(Target.All, after(tool, Target.All, Layer.Ink), "$tool")
            assertEquals(Target.Ink, after(tool, Target.All, Layer.Edit), "$tool")
            assertEquals(Target.All, after(tool, Target.All, Layer.Edit, Layer.Ink), "$tool")
            assertEquals(Target.Ink, after(tool, Target.Ink, Layer.Edit), "$tool: not its layer")
        }
    }

    @Test fun symbolAndCoverStayWithEditOffAndLeaveInkOnAll() {
        for (tool in listOf(Tool.Symbol, Tool.Cover)) {
            assertEquals(Target.Symbols, after(tool, Target.Symbols, Layer.Edit), "$tool")
            assertEquals(Target.All, after(tool, Target.All, Layer.Edit), "$tool")
            assertEquals(Target.Symbols, after(tool, Target.All, Layer.Ink), "$tool")
            assertEquals(Target.All, after(tool, Target.All, Layer.Ink, Layer.Edit), "$tool")
        }
    }

    @Test fun textToolIsTreatedLikeTheEraser() {
        assertEquals(Target.Symbols, after(Tool.Text, Target.Ink, Layer.Ink))
        assertEquals(Target.Ink, after(Tool.Text, Target.Symbols, Layer.Edit))
        assertEquals(Target.Symbols, after(Tool.Text, Target.All, Layer.Ink))
        assertEquals(Target.Ink, after(Tool.Text, Target.Ink, Layer.Text))
    }

    @Test fun aLayerTheTargetDoesNotUseChangesNothing() {
        assertEquals(Target.Ink, after(Tool.Eraser, Target.Ink, Layer.Edit))
        assertEquals(Target.Symbols, after(Tool.Lasso, Target.Symbols, Layer.Ink))
    }
}
