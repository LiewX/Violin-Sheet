package com.violinsheet.feature.annotation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal fun seeThroughLabel(layers: Set<Layer>): String {
    val names = Layer.entries.filter { it in layers }.map { it.name }
    return when (names.size) {
        0 -> ""
        1 -> "${names[0]} layer hidden"
        else -> "${names.dropLast(1).joinToString(", ")} and ${names.last()} layers hidden"
    }
}

@Composable
internal fun SeeThroughMessage(layers: Set<Layer>, onToggleBack: () -> Unit) {
    Surface(
        modifier = Modifier.height(40.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = BAR_ELEVATION,
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(VisibilityOffIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(seeThroughLabel(layers), style = MaterialTheme.typography.bodyMedium, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
            TextButton(
                onClick = onToggleBack,
                modifier = Modifier.height(32.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Text("Toggle back", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.inversePrimary)
            }
        }
    }
}
