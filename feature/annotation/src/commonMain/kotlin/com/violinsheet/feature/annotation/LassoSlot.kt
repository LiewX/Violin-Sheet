package com.violinsheet.feature.annotation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.violinsheet.core.ink.Selection
import com.violinsheet.feature.annotation.edit.EditSelection

private const val LASSO_SWATCHES = 3

internal data class LassoEnabled(
    val delete: Boolean = false,
    val copy: Boolean = false,
    val paste: Boolean = false,
    val recolour: Boolean = false,
)

internal fun lassoEnabled(
    state: ToolState,
    selection: Selection?,
    editSelection: EditSelection?,
    textIds: Set<Long>,
    canPaste: Boolean,
): LassoEnabled {
    val fits = misfitOf(state, selection, editSelection, textIds) == null
    return LassoEnabled(
        delete = selection != null || editSelection != null || textIds.isNotEmpty(),
        copy = fits && (selection != null || editSelection != null),
        paste = canPaste,
        recolour = fits && editSelection?.ids?.isNotEmpty() == true,
    )
}

internal class LassoControls(
    val onDelete: () -> Unit,
    val onCopy: () -> Unit,
    val onPaste: () -> Unit,
    val onRecolour: (Int) -> Unit,
)

@Composable
internal fun LassoActions(enabled: LassoEnabled, controls: LassoControls, palette: List<Int>, ringed: Int?, scroll: ScrollState) {
    LassoButton(DeleteIcon, "Delete selection", enabled.delete, controls.onDelete)
    LassoButton(CopyIcon, "Copy selection", enabled.copy, controls.onCopy)
    LassoButton(PasteIcon, "Paste", enabled.paste, controls.onPaste)
    ToolbarDivider()
    PaletteScroller(scroll, LASSO_SWATCHES) {
        palette.forEach { colour ->
            Choice(
                selected = enabled.recolour && colour == ringed,
                label = "Recolour ${colourName(colour, SYMBOL_COLOURS)}",
                onClick = { controls.onRecolour(colour) },
                enabled = enabled.recolour,
            ) { ColourDot(colour) }
        }
    }
}

@Composable
private fun LassoButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(CHOICE_SIZE)) { Icon(icon, contentDescription = label) }
}
