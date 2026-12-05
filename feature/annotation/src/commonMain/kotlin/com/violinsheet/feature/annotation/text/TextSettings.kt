package com.violinsheet.feature.annotation.text

import com.violinsheet.core.data.settings.ChoiceSetting
import com.violinsheet.core.data.settings.ChoiceSetting.Choice
import com.violinsheet.core.data.settings.ToggleSetting

object TextSettings {
    const val ITALIC = "italic"
    const val REGULAR = "regular"

    val defaultFont = ChoiceSetting(
        key = "text.defaultFont",
        group = "Text",
        title = "Default font",
        choices = listOf(Choice(ITALIC, "Italic"), Choice(REGULAR, "Regular")),
        default = ITALIC,
    )

    val askBeforeOpening = ToggleSetting(
        key = "text.askBeforeOpeningLink",
        group = "Links",
        title = "Ask before opening Links",
        default = true,
    )

    val all = listOf(defaultFont, askBeforeOpening)
}
