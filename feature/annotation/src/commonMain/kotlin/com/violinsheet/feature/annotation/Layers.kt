package com.violinsheet.feature.annotation

import com.violinsheet.core.ink.Selection
import com.violinsheet.feature.annotation.edit.EditSelection

enum class Layer(val bit: Int) { Ink(1), Edit(2), Text(4) }

enum class LayerView { Shown, SeeThrough, OutOfView }

const val SEE_THROUGH_ALPHA = 0.7f

data class LayerSwitches(val hidden: Set<Layer> = emptySet()) {
    val mask: Int get() = hidden.fold(0) { bits, layer -> bits or layer.bit }

    fun shown(layer: Layer): Boolean = layer !in hidden

    fun with(layer: Layer, shown: Boolean) = LayerSwitches(if (shown) hidden - layer else hidden + layer)

    companion object {
        fun fromMask(mask: Int) = LayerSwitches(Layer.entries.filterTo(HashSet()) { mask and it.bit != 0 })
    }
}

internal fun eraserLayers(target: Target): Set<Layer> = when (target) {
    Target.Ink -> setOf(Layer.Ink)
    Target.Symbols -> setOf(Layer.Edit)
    Target.All -> setOf(Layer.Ink, Layer.Edit)
}

internal fun ToolState.usedLayers(sideButton: Boolean): Set<Layer> {
    val own = when (tool) {
        Tool.Pen, Tool.Highlighter -> setOf(Layer.Ink)
        Tool.Symbol, Tool.Cover -> setOf(Layer.Edit)
        Tool.Text -> setOf(Layer.Text)
        Tool.Eraser -> eraserLayers(target)
        Tool.Lasso -> if (target == Target.All) Layer.entries.toSet() else eraserLayers(target)
    }
    return if (sideButton && tool != Tool.Text) own + eraserLayers(target) else own
}

internal fun selectedLayers(
    selection: Selection?,
    editSelection: EditSelection?,
    textIds: Set<Long>,
    textSelection: Long?,
    typingId: Long?,
): Set<Layer> = buildSet {
    if (selection != null) add(Layer.Ink)
    if (editSelection != null) add(Layer.Edit)
    if (textIds.isNotEmpty() || textSelection != null || typingId != null) add(Layer.Text)
}

internal fun layerView(
    layer: Layer,
    switches: LayerSwitches,
    pending: Set<Layer>,
    used: Set<Layer>,
    selected: Set<Layer>,
): LayerView = when {
    switches.shown(layer) -> LayerView.Shown
    layer in selected || (layer in used && layer !in pending) -> LayerView.SeeThrough
    else -> LayerView.OutOfView
}

private fun allowedSingles(tool: Tool): List<Target> = when (tool) {
    Tool.Pen, Tool.Highlighter -> listOf(Target.Ink)
    Tool.Symbol, Tool.Cover -> listOf(Target.Symbols)
    Tool.Text, Tool.Eraser, Tool.Lasso -> listOf(Target.Ink, Target.Symbols)
}

internal fun targetAfterHiding(tool: Tool, target: Target, layer: Layer, hidden: Set<Layer>): Target {
    if (layer !in eraserLayers(target)) return target
    return allowedSingles(tool).firstOrNull { single -> eraserLayers(single).none { it in hidden } } ?: target
}
