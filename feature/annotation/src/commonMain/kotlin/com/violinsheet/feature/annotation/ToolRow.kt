package com.violinsheet.feature.annotation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DRAWING_TOOLS = listOf(Tool.Pen, Tool.Highlighter, Tool.Symbol, Tool.Cover, Tool.Text)

private val BADGE_DISC = 14.dp
private val BADGE_ICON = 12.dp
private val BADGE_OFFSET = 20.5.dp
private val BADGE_TEXT = 8.sp

internal fun ToolState.badgeOf(tool: Tool): Target? = target.takeIf { tool in TARGET_TOOLS }

internal fun targetDescription(target: Target, selected: Boolean): String =
    if (selected) "Selected, Target: ${target.name}" else "Target: ${target.name}"

@Composable
internal fun ToolRow(state: ToolState, onTool: (Tool) -> Unit) {
    DRAWING_TOOLS.forEach { ToolButton(it, state, onTool) }
    ToolbarDivider()
    TARGET_TOOLS.forEach { ToolButton(it, state, onTool) }
}

@Composable
private fun ToolButton(tool: Tool, state: ToolState, onTool: (Tool) -> Unit) {
    val badge = state.badgeOf(tool)
    val selected = state.tool == tool
    Box {
        Choice(
            selected = selected,
            label = tool.name,
            onClick = { onTool(tool) },
            state = badge?.let { targetDescription(it, selected) },
        ) { Icon(toolIcon(tool), contentDescription = null) }
        if (badge != null) TargetBadge(badge)
    }
}

@Composable
private fun TargetBadge(target: Target) {
    Box(
        Modifier.offset(BADGE_OFFSET, BADGE_OFFSET)
            .size(BADGE_DISC)
            .background(MaterialTheme.colorScheme.surfaceColorAtElevation(BAR_ELEVATION), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when (target) {
            Target.Ink -> Icon(TargetInkIcon, contentDescription = null, modifier = Modifier.size(BADGE_ICON))
            Target.Symbols -> Icon(TargetSymbolsIcon, contentDescription = null, modifier = Modifier.size(BADGE_ICON))
            Target.All -> Text("all", fontSize = BADGE_TEXT, lineHeight = BADGE_TEXT, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
