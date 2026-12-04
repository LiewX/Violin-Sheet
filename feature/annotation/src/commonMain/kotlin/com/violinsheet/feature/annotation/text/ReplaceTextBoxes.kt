package com.violinsheet.feature.annotation.text

import com.violinsheet.core.data.text.TextBox
import com.violinsheet.feature.annotation.Command

internal class ReplaceTextBoxes(
    private val before: List<TextBox>,
    private val after: List<TextBox>,
    private val state: TextModeState,
) : Command {
    override fun apply() {
        state.swap(before, after)
        state.reselect(after)
    }

    override fun revert() {
        state.swap(after, before)
        state.reselect(before)
    }
}
