package com.violinsheet.feature.annotation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

private val SEGMENTS = listOf(Target.Ink to 46.dp, Target.Symbols to 78.dp, Target.All to 46.dp)
private val PILL = RoundedCornerShape(18.dp)

@Composable
internal fun TargetControl(target: Target, onTarget: (Target) -> Unit) {
    Row(Modifier.height(36.dp).clip(PILL).border(1.dp, MaterialTheme.colorScheme.outline, PILL)) {
        SEGMENTS.forEach { (segment, width) ->
            val selected = segment == target
            Box(
                Modifier.width(width).fillMaxHeight()
                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onTarget(segment) })
                    .clearAndSetSemantics { contentDescription = "Target ${segment.name}" },
                contentAlignment = Alignment.Center,
            ) { Text(segment.name, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
}
