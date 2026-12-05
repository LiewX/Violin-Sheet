package com.violinsheet.feature.annotation.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.violinsheet.feature.annotation.CHOICE_SIZE
import com.violinsheet.feature.annotation.Choice
import com.violinsheet.feature.annotation.CaretIcon
import com.violinsheet.feature.annotation.DISABLED_ALPHA
import com.violinsheet.feature.annotation.DeleteIcon
import com.violinsheet.feature.annotation.ColourDot
import com.violinsheet.feature.annotation.LocalSlotFullWidth
import com.violinsheet.feature.annotation.Panel
import com.violinsheet.feature.annotation.SWATCH_GAP
import com.violinsheet.feature.annotation.ToolPanelState
import com.violinsheet.feature.annotation.ToolbarDivider
import com.violinsheet.feature.annotation.anchorsPanel
import com.violinsheet.feature.annotation.edit.symbol.HairpinIcon
import com.violinsheet.feature.annotation.edit.symbol.SymbolGlyph
import com.violinsheet.feature.annotation.edit.symbol.SymbolGroup
import com.violinsheet.feature.annotation.edit.symbol.SymbolGroupIcon
import com.violinsheet.feature.annotation.edit.symbol.SymbolKind
import com.violinsheet.feature.annotation.edit.symbol.SymbolShape
import com.violinsheet.feature.annotation.edit.symbol.SlurIcon
import com.violinsheet.feature.annotation.edit.symbol.rememberSymbolFont
import com.violinsheet.feature.annotation.edit.symbol.toolbarBox

/** Room for Dynamics' eight Symbol buttons (the largest group), so the slot doesn't change with the group. */
private const val MOST_SYMBOLS = 8
private val SYMBOLS_WIDTH = CHOICE_SIZE * MOST_SYMBOLS + SWATCH_GAP * (MOST_SYMBOLS - 1)
private val GROUP_SWITCH_WIDTH = 50.dp

@Composable
internal fun CoverSlot(hasSelection: Boolean, onDelete: () -> Unit) {
    IconButton(onClick = onDelete, enabled = hasSelection, modifier = Modifier.size(CHOICE_SIZE)) {
        Icon(DeleteIcon, contentDescription = "Delete Cover")
    }
    ToolbarDivider()
    Text("Drag over a printed marking", style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun SymbolSlot(tools: EditTools, onTools: (EditTools) -> Unit, panel: ToolPanelState, symbolColour: Int) {
    val font = rememberSymbolFont()
    Row(
        Modifier.width(GROUP_SWITCH_WIDTH).height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .anchorsPanel(panel, Panel.SymbolGroup)
            .clickable(role = Role.Button) { panel.toggle(Panel.SymbolGroup) }
            .clearAndSetSemantics { contentDescription = "Choose Symbol group" },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SymbolGroupIcon(tools.group, font)
        Icon(CaretIcon, contentDescription = null, modifier = Modifier.size(16.dp))
    }
    ToolbarDivider()
    val symbolsWidth = if (LocalSlotFullWidth.current) Modifier.width(SYMBOLS_WIDTH) else Modifier
    Row(symbolsWidth, horizontalArrangement = Arrangement.spacedBy(SWATCH_GAP)) {
        tools.group.kinds.forEach { kind ->
            Choice(tools.kind == kind, kind.label, { onTools(tools.copy(kind = kind)) }) {
                when (kind.shape) {
                    SymbolShape.Glyph -> SymbolGlyph(kind.codepoint, toolbarBox(kind), font)
                    SymbolShape.Slur -> Icon(SlurIcon, contentDescription = null)
                    // The group's icon is a crescendo; a decrescendo is its mirror image.
                    SymbolShape.Hairpin -> Icon(
                        HairpinIcon,
                        contentDescription = null,
                        modifier = if (kind == SymbolKind.HairpinDecrescendo) Modifier.scale(scaleX = -1f, scaleY = 1f) else Modifier,
                    )
                }
            }
        }
    }
    ToolbarDivider()
    Choice(
        selected = panel.open == Panel.SymbolPalette,
        label = "Symbol colour",
        onClick = { panel.toggle(Panel.SymbolPalette) },
        modifier = Modifier.anchorsPanel(panel, Panel.SymbolPalette),
    ) {
        ColourDot(symbolColour)
    }
    Choice(
        selected = panel.open == Panel.SymbolScale,
        label = "Symbol scale",
        onClick = { panel.toggle(Panel.SymbolScale) },
        modifier = Modifier.anchorsPanel(panel, Panel.SymbolScale),
    ) {
        Text("AA", style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * The group panel's content: the six groups as their printed representatives, the current one filled. A group with no
 * kinds yet is greyed out. Choosing a group shows its Symbols and closes the panel.
 */
@Composable
internal fun SymbolGroupPanel(tools: EditTools, onTools: (EditTools) -> Unit, panel: ToolPanelState) {
    val font = rememberSymbolFont()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SymbolGroup.entries.forEach { group ->
            val current = tools.group == group
            val enabled = group.kinds.isNotEmpty()
            Box(
                Modifier.size(CHOICE_SIZE)
                    .clip(CircleShape)
                    .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .selectable(selected = current, enabled = enabled, role = Role.RadioButton, onClick = {
                        if (!current) onTools(tools.copy(group = group, kind = group.kinds.first()))
                        panel.close()
                    })
                    .clearAndSetSemantics { contentDescription = "${group.name} group" }
                    .alpha(if (enabled) 1f else DISABLED_ALPHA),
                contentAlignment = Alignment.Center,
            ) { SymbolGroupIcon(group, font) }
        }
    }
}
