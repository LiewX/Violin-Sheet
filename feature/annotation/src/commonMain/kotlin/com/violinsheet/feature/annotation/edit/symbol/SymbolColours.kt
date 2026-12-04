package com.violinsheet.feature.annotation.edit.symbol

import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.feature.annotation.EditSettings
import com.violinsheet.feature.annotation.Panel
import com.violinsheet.feature.settings.PaletteEdit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The Symbol palette (ARGB, in order) and the colour new Symbols are placed in. [current] is [palette]'s first colour unless picked. */
data class SymbolPalette(val palette: List<Int> = EditSettings.symbolPalette.default, val picked: Int? = null) {
    val current: Int get() = picked?.takeIf { it in palette } ?: palette.first()

    /** [colour] appended unless there already (one swatch per colour), and current. */
    fun added(colour: Int) = SymbolPalette(PaletteEdit(palette).added(colour).colours, colour)

    /** [old] replaced in its place by [new] (merging into an existing swatch), and current. */
    fun replaced(old: Int, new: Int) = SymbolPalette(PaletteEdit(palette).replaced(old, new).colours, new)

    /** What Save in the colour panel [panel] does with [colour]; other panels change nothing. */
    fun saved(panel: Panel, colour: Int) = when (panel) {
        is Panel.EditColour -> replaced(panel.argb, colour)
        Panel.AddColour -> added(colour)
        else -> this
    }
}

/** The Lasso swatch to ring: the colour every selected Symbol has, if it is in [palette]; none when they differ, have none or it isn't there. */
internal fun ringedColour(selected: List<Int>, palette: List<Int>): Int? =
    selected.distinct().singleOrNull()?.takeIf { it in palette }

/** The Lasso swatch to ring for the Symbols of [all] with the [selected] ids (none selected when null). */
internal fun ringedColour(all: List<Symbol>, selected: Set<Long>?, palette: List<Int>): Int? =
    ringedColour(if (selected == null) emptyList() else all.filter { it.id in selected }.map { it.colour }, palette)

/**
 * Edit mode's Symbol colour on one open Sheet. The palette is app-wide (EditSettings.symbolPalette), loaded when the Sheet opens and
 * saved on every change; the colour to place in lasts only while the Sheet is open: a Sheet opens on the palette's first colour.
 */
internal class SymbolColours(private val settings: SettingsStore, scope: CoroutineScope) {
    private val _state = MutableStateFlow(SymbolPalette())
    val state: StateFlow<SymbolPalette> = _state.asStateFlow()

    // Only a palette change made before the load landed wins over the stored palette; a pick keeps through it.
    private var paletteChanged = false

    init {
        scope.launch {
            val loaded = settings.observe(EditSettings.symbolPalette).first()
            _state.update { if (paletteChanged) it else it.copy(palette = loaded) }
        }
    }

    /** New Symbols are placed in [colour], one of the palette. */
    fun pick(colour: Int) {
        _state.update { if (colour in it.palette) it.copy(picked = colour) else it }
    }

    /** Save in the colour panel [panel]: the palette change is saved as the Setting. */
    fun save(panel: Panel, colour: Int) = store(_state.value.saved(panel, colour))

    fun saveKeepingPick(panel: Panel, colour: Int) {
        val before = _state.value
        val picked = if (panel is Panel.EditColour && panel.argb == before.current) colour else before.picked
        store(before.saved(panel, colour).copy(picked = picked))
    }

    private fun store(after: SymbolPalette) {
        paletteChanged = true
        val before = _state.value
        _state.value = after
        if (after.palette != before.palette) settings.set(EditSettings.symbolPalette, after.palette)
    }
}
