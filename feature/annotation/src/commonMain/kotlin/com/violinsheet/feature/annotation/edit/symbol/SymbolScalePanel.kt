package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.violinsheet.feature.settings.StepSlider
import kotlinx.coroutines.flow.StateFlow

/**
 * The Symbol tool's AA panel: the open Sheet's factor on every Symbol's size, 50–200 % in 5 % steps, with its "% label".
 * Moving the slider resizes the Symbols live ([onScale]); letting go, or the panel closing mid-drag, saves it ([onSave]).
 * Not an undo step.
 */
@Composable
internal fun SymbolScalePanel(scale: StateFlow<Float>, onScale: (Float) -> Unit, onSave: () -> Unit) {
    val value by scale.collectAsState()
    val save by rememberUpdatedState(onSave)
    var dragging by remember { mutableStateOf(false) }
    val finish = {
        if (dragging) {
            dragging = false
            save()
        }
    }
    DisposableEffect(Unit) { onDispose { finish() } }
    Row(Modifier.width(320.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        StepSlider(
            snapSymbolScale(value),
            SYMBOL_SCALE_RANGE,
            SYMBOL_SCALE_STEP,
            onValueChange = {
                dragging = true
                onScale(snapSymbolScale(it))
            },
            modifier = Modifier.weight(1f).semantics { contentDescription = "Symbol scale slider" },
            onValueChangeFinished = finish,
        )
        Text(
            symbolScaleLabel(value),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(56.dp),
        )
    }
}
