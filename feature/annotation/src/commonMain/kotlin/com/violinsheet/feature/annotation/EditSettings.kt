package com.violinsheet.feature.annotation

import com.violinsheet.core.data.settings.PaletteSetting

/** Symbol colour presets: black, blue, red (SPECS: Edit mode, Colour). They are the pen's, so the two palettes match. */
val SYMBOL_COLOURS = PEN_COLOURS.take(3)

/**
 * Settings declared by Edit mode. A Sheet starts on the Symbol palette's first colour: there is no stored default colour.
 */
object EditSettings {
    val symbolPalette = PaletteSetting("edit.symbolPalette", "Edit", "Symbol palette", SYMBOL_COLOURS.map { it.argb })

    val all = listOf(symbolPalette)
}
