package com.violinsheet.feature.annotation.text

import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.feature.annotation.Panel
import com.violinsheet.feature.annotation.edit.symbol.SymbolColours
import com.violinsheet.feature.annotation.edit.symbol.SymbolPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

internal const val NEW_SIZE_IN_SPACES = 2.2f
internal const val MIN_SIZE_PERCENT = 50
internal const val MAX_SIZE_PERCENT = 200
internal const val SIZE_PERCENT_STEP = 5
private const val BLACK = 0xFF000000.toInt()

data class NextBoxStyle(val italic: Boolean, val colour: Int = BLACK, val percent: Int = 100)

internal class TextStyle(
    private val text: TextModeState,
    settings: SettingsStore,
    private val colours: SymbolColours,
    private val staffSpace: (pageIndex: Int) -> Float,
    scope: CoroutineScope,
) {
    private val _next = MutableStateFlow(NextBoxStyle(italic = TextSettings.defaultFont.default == TextSettings.ITALIC))
    val next: StateFlow<NextBoxStyle> = _next.asStateFlow()

    val palette: StateFlow<SymbolPalette> = colours.state

    private var fontSet = false

    private class Sizing(val before: TextBox?, var percent: Int)

    private var sizing: Sizing? = null

    val busy: Boolean get() = sizing != null

    init {
        scope.launch {
            val stored = settings.observe(TextSettings.defaultFont).first()
            if (!fontSet) _next.update { it.copy(italic = stored == TextSettings.ITALIC) }
        }
    }

    fun defaultSize(pageIndex: Int): Float = NEW_SIZE_IN_SPACES * staffSpace(pageIndex)

    fun newBoxSize(pageIndex: Int): Float = _next.value.percent / 100f * defaultSize(pageIndex)

    fun setItalic(italic: Boolean) {
        if (change { it.copy(italic = italic) }) return
        fontSet = true
        _next.update { it.copy(italic = italic) }
    }

    fun pickColour(colour: Int) {
        if (!change { it.copy(colour = colour) }) _next.update { it.copy(colour = colour) }
    }

    fun saveColour(panel: Panel, colour: Int) {
        colours.saveKeepingPick(panel, colour)
        when (panel) {
            Panel.AddColour -> pickColour(colour)
            is Panel.EditColour -> _next.update { if (it.colour == panel.argb) it.copy(colour = colour) else it }
            else -> Unit
        }
    }

    fun ringedColour(): Int? = (target()?.colour ?: _next.value.colour).takeIf { it in colours.state.value.palette }

    fun shownPercent(): Int = target()?.let { (it.size / defaultSize(it.pageIndex) * 100).roundToInt() } ?: _next.value.percent

    fun knobPercent(): Int = shownPercent().coerceIn(MIN_SIZE_PERCENT, MAX_SIZE_PERCENT)

    fun startSizing() {
        endSizing()
        sizing = Sizing(target(), knobPercent())
    }

    fun sizeTo(percent: Int) {
        val now = sizing ?: return
        val stepped = (percent.toFloat() / SIZE_PERCENT_STEP).roundToInt() * SIZE_PERCENT_STEP
        val value = stepped.coerceIn(MIN_SIZE_PERCENT, MAX_SIZE_PERCENT)
        if (value == now.percent) return
        now.percent = value
        val before = now.before ?: return _next.update { it.copy(percent = value) }
        val box = text.boxes.value.firstOrNull { it.id == before.id } ?: return
        val after = box.copy(size = value / 100f * defaultSize(box.pageIndex))
        if (text.typing.value?.draft?.id == box.id) text.editDraft(after) else text.show(after)
    }

    fun endSizing() {
        val before = sizing?.before
        sizing = null
        if (before == null || text.typing.value?.draft?.id == before.id) return
        val after = text.boxes.value.firstOrNull { it.id == before.id } ?: return
        text.replace(listOf(before), listOf(after))
    }

    private fun target(): TextBox? = text.typing.value?.draft ?: text.selectedBox()

    private fun change(edit: (TextBox) -> TextBox): Boolean {
        text.typing.value?.let {
            text.editDraft(edit(it.draft))
            return true
        }
        val box = text.selectedBox() ?: return false
        text.replace(listOf(box), listOf(edit(box)))
        return true
    }
}
