package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.violinsheet.feature.annotation.CHOICE_SIZE
import com.violinsheet.feature.annotation.Choice
import com.violinsheet.feature.annotation.DeleteIcon
import com.violinsheet.feature.annotation.LinkIcon
import com.violinsheet.feature.annotation.Panel
import com.violinsheet.feature.annotation.PaletteSwatches
import com.violinsheet.feature.annotation.SYMBOL_COLOURS
import com.violinsheet.feature.annotation.ToolPanelState
import com.violinsheet.feature.annotation.ToolbarDivider
import com.violinsheet.feature.annotation.resources.Edwin_Italic
import com.violinsheet.feature.annotation.resources.Edwin_Roman
import com.violinsheet.feature.annotation.resources.Res
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.Font

private const val TEXT_SWATCHES = 3
private val FONT_HALF_WIDTH = 72.dp
private const val BLACK = 0xFF000000.toInt()

internal data class TextSlotState(
    val italic: Boolean = true,
    val colour: Int = BLACK,
    val ringed: Int? = null,
    val palette: List<Int> = emptyList(),
    val hasSelection: Boolean = false,
    val link: String? = null,
)

internal fun TextModeState.slotState(): Flow<TextSlotState> =
    combine(boxes, selection, typing, style.next, style.palette) { all, selected, typed, next, palette ->
        val target = typed?.draft ?: selected?.let { id -> all.firstOrNull { it.id == id } }
        TextSlotState(
            italic = target?.italic ?: next.italic,
            colour = target?.colour ?: next.colour,
            ringed = style.ringedColour(),
            palette = palette.palette,
            hasSelection = selected != null,
            link = target?.link,
        )
    }.distinctUntilChanged()

@Composable
internal fun TextSlot(state: TextSlotState, style: TextStyle, panel: ToolPanelState, onLink: () -> Unit, onDelete: () -> Unit) {
    FontSwitch(state.italic, style::setItalic)
    ToolbarDivider()
    PaletteSwatches(
        state.palette, state.colour, "text", SYMBOL_COLOURS, rememberScrollState(), panel,
        visible = TEXT_SWATCHES, ringed = state.ringed, onPick = style::pickColour,
    )
    ToolbarDivider()
    Box(
        Modifier.onGloballyPositioned {
            panel.anchor = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
        },
    ) {
        Choice(selected = panel.open == Panel.TextSize, label = "Text size", onClick = { panel.toggle(Panel.TextSize) }) {
            Text("Aa", style = MaterialTheme.typography.labelLarge)
        }
    }
    ToolbarDivider()
    IconButton(onClick = onLink, enabled = state.hasSelection, modifier = Modifier.size(CHOICE_SIZE)) {
        Icon(LinkIcon, contentDescription = "Link")
    }
    IconButton(onClick = onDelete, enabled = state.hasSelection, modifier = Modifier.size(CHOICE_SIZE)) {
        Icon(DeleteIcon, contentDescription = "Delete Text box")
    }
}

@Composable
private fun FontSwitch(italic: Boolean, onItalic: (Boolean) -> Unit) {
    val roman = Font(Res.font.Edwin_Roman, style = FontStyle.Normal)
    val italicFont = Font(Res.font.Edwin_Italic, style = FontStyle.Italic)
    val family = remember(roman, italicFont) { FontFamily(roman, italicFont) }
    Row(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        FontHalf("Italic", FontStyle.Italic, family, selected = italic) { onItalic(true) }
        FontHalf("Regular", FontStyle.Normal, family, selected = !italic) { onItalic(false) }
    }
}

@Composable
private fun FontHalf(label: String, fontStyle: FontStyle, family: FontFamily, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.width(FONT_HALF_WIDTH).fillMaxHeight()
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "$label font" },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontFamily = family, fontStyle = fontStyle, fontSize = 17.sp, maxLines = 1, softWrap = false)
    }
}
