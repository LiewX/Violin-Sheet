package com.violinsheet.feature.annotation

import kotlinx.coroutines.flow.StateFlow

internal class LayerActions(
    private val layers: LayerState,
    private val toolState: StateFlow<ToolState>,
    private val erasingAll: StateFlow<Boolean>,
    private val selected: () -> Set<Layer>,
    private val clearSelection: () -> Unit,
    private val change: (ToolState) -> Unit,
    private val moveTextTarget: (ToolState) -> Unit,
) {
    fun setShown(layer: Layer, shown: Boolean) {
        val before = layers.switches.value ?: return
        layers.set(layer, shown)
        if (shown || !before.shown(layer)) return
        if (layer in selected()) clearSelection()
        val now = toolState.value
        val target = targetAfterHiding(now.tool, now.target, layer, layers.switches.value?.hidden.orEmpty())
        if (target == now.target) return
        if (now.tool == Tool.Text) moveTextTarget(now.copy(target = target)) else change(now.copy(target = target))
    }

    fun eraseHovered(held: Boolean) {
        layers.setHover(held)
        val now = toolState.value
        if (held && now.tool != Tool.Text) layers.wake(eraserLayers(now.target))
    }

    fun textOutOfView(): Boolean {
        val switches = layers.switches.value ?: return true
        val used = toolState.value.usedLayers(erasingAll.value || layers.hover.value)
        return layerView(Layer.Text, switches, layers.pending.value, used, selected()) == LayerView.OutOfView
    }
}
