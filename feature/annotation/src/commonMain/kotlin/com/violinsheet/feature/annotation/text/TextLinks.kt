package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.text.TextBox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal data class LinkPrompt(val boxId: Long, val url: String, val ask: Boolean)

internal class TextLinks(
    private val text: TextModeState,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) {
    var press: ((Offset) -> TextBox?)? = null

    private val _prompt = MutableStateFlow<LinkPrompt?>(null)
    val prompt: StateFlow<LinkPrompt?> = _prompt.asStateFlow()

    init {
        scope.launch {
            text.boxes.collect { boxes ->
                val shown = _prompt.value ?: return@collect
                if (boxes.none { it.id == shown.boxId && it.link == shown.url }) _prompt.value = null
            }
        }
    }

    var hidden: () -> Boolean = { false }

    fun at(position: Offset): TextBox? = if (hidden()) null else press?.invoke(position)

    fun tapped(box: TextBox) {
        val url = box.link ?: return
        val tappedAt = dismissals
        scope.launch {
            val ask = settings.observe(TextSettings.askBeforeOpening).first()
            val current = text.boxes.value.firstOrNull { it.id == box.id }?.link
            if (dismissals == tappedAt && current == url) _prompt.value = LinkPrompt(box.id, url, ask)
        }
    }

    fun dismiss() {
        dismissals++
        _prompt.value = null
    }

    fun save(url: String) = set(url)

    fun remove() = set(null)

    private var dismissals = 0

    private fun set(url: String?) {
        if (text.typing.value != null) return
        val box = text.selectedBox() ?: return
        text.replace(listOf(box), listOf(box.copy(link = url)))
    }
}
