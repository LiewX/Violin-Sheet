package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.violinsheet.feature.annotation.ToolPanelState

@Composable
internal fun LinkPanel(text: TextModeState, panel: ToolPanelState) {
    val selection by text.selection.collectAsState()
    val boxes by text.boxes.collectAsState()
    val boxId = remember { selection }
    LaunchedEffect(selection) { if (selection != boxId || selection == null) panel.close() }
    val current = boxes.firstOrNull { it.id == selection }?.link
    var value by remember(boxId) { mutableStateOf(current ?: "") }
    val error = linkError(value)
    val canSave = value.isNotBlank() && error == null
    val save = {
        if (canSave) {
            text.links.save(normalisedLink(value))
            panel.close()
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text("Link") },
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (current != null) {
                TextButton(onClick = {
                    text.links.remove()
                    panel.close()
                }) { Text("Remove link") }
            }
            TextButton(onClick = panel::close) { Text("Cancel") }
            Button(onClick = { save() }, enabled = canSave) { Text("Save") }
        }
    }
}
