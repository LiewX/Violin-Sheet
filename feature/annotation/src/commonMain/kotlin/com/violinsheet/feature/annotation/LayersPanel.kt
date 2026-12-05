package com.violinsheet.feature.annotation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

@Composable
internal fun LayersPanel(switches: LayerSwitches, onShown: (Layer, Boolean) -> Unit) {
    Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Layer.entries.forEach { layer ->
            val shown = switches.shown(layer)
            Row(
                Modifier.width(240.dp).toggleable(shown, role = Role.Switch, onValueChange = { onShown(layer, it) }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("${layer.name} layer", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = shown, onCheckedChange = null)
            }
        }
    }
}
