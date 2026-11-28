package com.violinsheet.feature.annotation.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.violinsheet.feature.annotation.ColourPanel
import com.violinsheet.feature.annotation.Panel
import com.violinsheet.feature.annotation.PaletteSwatches
import com.violinsheet.feature.annotation.SWATCH_GAP
import com.violinsheet.feature.annotation.SYMBOL_COLOURS
import com.violinsheet.feature.annotation.ToolPanelState
import com.violinsheet.feature.annotation.edit.symbol.SymbolPalette

/**
 * Edit mode's panel content for the Symbol palette ([Panel.SymbolPalette]) and the colour picker opened from it. The
 * palette shows no text: its swatches (the current one ringed) and + Add colour. [onPick] sets the colour new Symbols are
 * placed in (and recolours a selected Symbol); [onSave] is Save in the picker.
 */
@Composable
internal fun SymbolColourPanel(
    open: Panel,
    panel: ToolPanelState,
    colours: SymbolPalette,
    onPick: (Int) -> Unit,
    onSave: (Panel, Int) -> Unit,
) {
    when (open) {
        Panel.SymbolPalette -> Row(horizontalArrangement = Arrangement.spacedBy(SWATCH_GAP), verticalAlignment = Alignment.CenterVertically) {
            PaletteSwatches(colours.palette, colours.current, "symbol", SYMBOL_COLOURS, rememberScrollState(), panel) {
                onPick(it)
                panel.close()
            }
        }
        Panel.AddColour, is Panel.EditColour -> ColourPanel(panel, open, "symbol", SYMBOL_COLOURS) { onSave(open, it) }
        else -> Unit
    }
}
