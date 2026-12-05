package com.violinsheet.feature.annotation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/** What the toolbar's Undo and Redo buttons do, and whether each has anything to do. */
class UndoControls(val canUndo: Boolean, val canRedo: Boolean, val onUndo: () -> Unit, val onRedo: () -> Unit)

internal class PaletteScrolls(val pen: ScrollState, val highlighter: ScrollState, val recolour: ScrollState)

@Composable
internal fun rememberPaletteScrolls(tools: InkTools): PaletteScrolls {
    val pen = rememberScrollState()
    val highlighter = rememberScrollState()
    val recolour = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(tools.palettes.pen, tools.pen.colour) { pen.reveal(tools.palettes.pen.indexOf(tools.pen.colour), density) }
    LaunchedEffect(tools.palettes.highlighter, tools.highlighter.colour) {
        highlighter.reveal(tools.palettes.highlighter.indexOf(tools.highlighter.colour), density)
    }
    return remember(pen, highlighter, recolour) { PaletteScrolls(pen, highlighter, recolour) }
}

/** Scrolls the palette just enough to show swatch [index] whole; nothing if it is already shown, or not there. */
private suspend fun ScrollState.reveal(index: Int, density: Density) {
    if (index < 0) return
    val (start, end, width) = with(density) {
        val start = (CHOICE_SIZE.roundToPx() + SWATCH_GAP.roundToPx()) * index
        Triple(start, start + CHOICE_SIZE.roundToPx(), paletteWidthPx())
    }
    when {
        start < value -> animateScrollTo(start)
        end > value + width -> animateScrollTo(end - width)
    }
}

@Composable
internal fun ToolbarDivider() = VerticalDivider(Modifier.padding(horizontal = 4.dp).size(width = 1.dp, height = 28.dp))

/**
 * A round toolbar choice, ringed when [selected]. Greyed out and inert when not [enabled] (an unbuilt control,
 * design Decision 1). The [label] is its only accessible text, on the same node as its checked state.
 */
@Composable
internal fun Choice(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    state: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier.size(CHOICE_SIZE)
            .clip(CircleShape)
            .border(if (selected) 2.dp else 0.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label
                if (state != null) stateDescription = state
            }
            // A layer that stays in the chain: Modifier.alpha drops its layer at 1f, and that change lost the ring
            // drawn in the same frame when a Lasso swatch turned enabled and ringed at once (#32).
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Material's opacity for disabled content. */
internal const val DISABLED_ALPHA = 0.38f
