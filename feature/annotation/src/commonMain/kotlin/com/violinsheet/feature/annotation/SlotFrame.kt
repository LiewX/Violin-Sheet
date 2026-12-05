package com.violinsheet.feature.annotation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Every tool's slot is this wide where the screen allows, so the bar keeps one width across tools (design §6). */
internal val SLOT_WIDTH = 540.dp

@Composable
internal fun RowScope.SlotFrame(tool: Tool, content: @Composable () -> Unit) {
    val scroll = key(tool) { rememberScrollState() }
    BoxWithConstraints(
        Modifier.weight(1f, fill = false).width(SLOT_WIDTH).height(CHOICE_SIZE).fadedEdges(scroll),
        contentAlignment = Alignment.CenterStart,
    ) {
        CompositionLocalProvider(LocalSlotFullWidth provides (constraints.maxWidth >= with(LocalDensity.current) { SLOT_WIDTH.roundToPx() })) {
            Row(
                Modifier.horizontalScroll(scroll),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { content() }
        }
    }
}

internal val LocalSlotFullWidth = compositionLocalOf { true }
