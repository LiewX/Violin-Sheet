package com.violinsheet.feature.annotation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

internal fun LayerView?.alpha() = if (this == LayerView.SeeThrough) SEE_THROUGH_ALPHA else 1f

@Composable
fun rememberLayerViews(viewModel: AnnotationViewModel, withHover: Boolean = true): Map<Layer, LayerView>? {
    val switches by viewModel.layers.switches.collectAsState()
    val pending by viewModel.layers.pending.collectAsState()
    val hover by viewModel.layers.hover.collectAsState()
    val erasingAll by viewModel.erasingAll.collectAsState()
    val toolState by viewModel.toolState.collectAsState()
    val selection by viewModel.selection.collectAsState()
    val editSelection by viewModel.editSelection.collectAsState()
    val textIds by viewModel.text.lasso.ids.collectAsState()
    val textSelection by viewModel.text.selection.collectAsState()
    val typing by viewModel.text.typing.collectAsState()
    val loaded = switches ?: return null
    val used = toolState.usedLayers(erasingAll || (withHover && hover))
    val selected = selectedLayers(selection, editSelection, textIds, textSelection, typing?.draft?.id)
    return Layer.entries.associateWith { layerView(it, loaded, pending, used, selected) }
}
