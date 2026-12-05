package com.violinsheet.feature.annotation

import com.violinsheet.core.data.layer.LayerSwitchStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class LayerState(
    private val sheetId: Long,
    private val store: LayerSwitchStore?,
    private val scope: CoroutineScope,
    private val watch: (Deferred<Unit>) -> Unit,
) {
    private val _switches = MutableStateFlow<LayerSwitches?>(null)
    val switches: StateFlow<LayerSwitches?> = _switches.asStateFlow()

    private val _pending = MutableStateFlow<Set<Layer>>(emptySet())
    val pending: StateFlow<Set<Layer>> = _pending.asStateFlow()

    private val _hover = MutableStateFlow(false)
    val hover: StateFlow<Boolean> = _hover.asStateFlow()

    fun load() {
        if (store == null) return loaded(0)
        scope.launch { loaded(store.hiddenLayers(sheetId)) }
    }

    private fun loaded(mask: Int) {
        val loaded = LayerSwitches.fromMask(mask)
        _switches.value = loaded
        _pending.value = loaded.hidden
    }

    fun set(layer: Layer, shown: Boolean) {
        val now = _switches.value ?: return
        val next = now.with(layer, shown)
        if (next == now) return
        _switches.value = next
        _pending.value = if (shown) _pending.value - layer else _pending.value + layer
        store?.let { watch(it.saveHiddenLayers(sheetId, next.mask)) }
    }

    fun wake(layers: Set<Layer>) {
        if (layers.any { it in _pending.value }) _pending.value = _pending.value - layers
    }

    fun setHover(held: Boolean) {
        _hover.value = held
    }
}
