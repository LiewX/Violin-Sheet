package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.feature.annotation.text.TextModeState

internal class FingerTap(
    private val text: TextModeState,
    private val busy: () -> Boolean,
    private val clear: () -> Unit,
    private val wakeText: () -> Unit,
) {
    fun tap(atEdge: Boolean, position: Offset): Boolean {
        if (text.typing.value != null) {
            if (text.requestCursor(position)) return true
            val link = text.links.at(position)
            if (link != null) {
                clear()
                text.links.tapped(link)
            } else if (atEdge || !textTap(position)) clear()
            return true
        }
        if (!busy()) text.links.at(position)?.let { text.links.tapped(it); return true }
        if (!atEdge && !busy() && !textTap(position)) clear()
        return false
    }

    fun linkAt(position: Offset): TextBox? = if (busy()) null else text.links.at(position)

    private fun textTap(position: Offset): Boolean = text.fingerTap(position).also { if (it) wakeText() }
}
