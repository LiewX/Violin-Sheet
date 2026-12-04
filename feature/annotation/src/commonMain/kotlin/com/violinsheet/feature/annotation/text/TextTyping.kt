package com.violinsheet.feature.annotation.text

import com.violinsheet.core.data.text.TextBox

internal data class TextTyping(val before: TextBox?, val draft: TextBox) {
    val takesBack: Boolean get() = before == null || draft != before

    val dropsOnly: Boolean get() = before == null && draft.text.isBlank()
}
