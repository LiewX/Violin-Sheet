package com.violinsheet.feature.annotation

import com.violinsheet.core.ink.DrawTool
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.InkTool
import com.violinsheet.core.ink.Lasso
import com.violinsheet.feature.settings.PaletteEdit

/** The app-wide pen and highlighter Palettes (InkSettings), ARGB in toolbar order. */
data class Palettes(
    val pen: List<Int> = InkSettings.penPalette.default,
    val highlighter: List<Int> = InkSettings.highlighterPalette.default,
)

/** The app-wide Size presets per tool (InkSettings), in points on the Page; small to large except while one is dragged. */
data class SizePresets(
    val pen: List<Float> = InkSettings.penSizes.default,
    val highlighter: List<Float> = InkSettings.highlighterSizes.default,
    val eraser: List<Float> = InkSettings.eraserSizes.default,
)

data class InkTools(
    val pen: DrawTool,
    val highlighter: DrawTool,
    val eraser: Eraser,
    val includePartlyEnclosed: Boolean = false,
    val palettes: Palettes = Palettes(),
    val sizes: SizePresets = SizePresets(),
) {
    fun current(tool: Tool): InkTool = when (tool) {
        Tool.Pen, Tool.Symbol, Tool.Cover, Tool.Text -> pen
        Tool.Highlighter -> highlighter
        Tool.Eraser -> eraser
        Tool.Lasso -> Lasso
    }

    fun sizesOf(tool: Tool): List<Float> = when (tool) {
        Tool.Pen -> sizes.pen
        Tool.Highlighter -> sizes.highlighter
        Tool.Eraser -> sizes.eraser
        Tool.Lasso, Tool.Symbol, Tool.Cover, Tool.Text -> emptyList()
    }
}

fun InkTools.withColourAdded(tool: Tool, colour: Int): InkTools = withPalette(tool, colour) { PaletteEdit(it).added(colour).colours }

fun InkTools.withColourReplaced(tool: Tool, old: Int, new: Int): InkTools =
    withPalette(tool, new) { PaletteEdit(it).replaced(old, new).colours }

private fun InkTools.withPalette(tool: Tool, selected: Int, change: (List<Int>) -> List<Int>): InkTools = when (tool) {
    Tool.Pen -> copy(palettes = palettes.copy(pen = change(palettes.pen)), pen = pen.copy(colour = selected))
    Tool.Highlighter ->
        copy(palettes = palettes.copy(highlighter = change(palettes.highlighter)), highlighter = highlighter.copy(colour = selected))
    Tool.Eraser, Tool.Lasso, Tool.Symbol, Tool.Cover, Tool.Text -> this
}

fun InkTools.withPreset(tool: Tool, index: Int, size: Float): InkTools =
    withSizes(tool, size) { it.toMutableList().apply { set(index, size) } }

fun InkTools.withPresetsSorted(tool: Tool, index: Int, from: Float): Pair<InkTools, Int> {
    val settled = sizesSetting(tool)?.settle(sizesOf(tool), index, from) ?: return this to index
    val moved = settled.indexOf(index)
    return withSizes(tool, settled.sizes[moved]) { settled.sizes } to moved
}

private fun InkTools.withSizes(tool: Tool, selected: Float, change: (List<Float>) -> List<Float>): InkTools = when (tool) {
    Tool.Pen -> copy(sizes = sizes.copy(pen = change(sizes.pen)), pen = pen.copy(size = selected))
    Tool.Highlighter -> copy(sizes = sizes.copy(highlighter = change(sizes.highlighter)), highlighter = highlighter.copy(size = selected))
    Tool.Eraser -> copy(sizes = sizes.copy(eraser = change(sizes.eraser)), eraser = eraser.copy(size = selected))
    Tool.Lasso, Tool.Symbol, Tool.Cover, Tool.Text -> this
}
