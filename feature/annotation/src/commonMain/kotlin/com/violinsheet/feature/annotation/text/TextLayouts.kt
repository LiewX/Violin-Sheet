package com.violinsheet.feature.annotation.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.feature.annotation.resources.Edwin_Italic
import com.violinsheet.feature.annotation.resources.Edwin_Roman
import com.violinsheet.feature.annotation.resources.Res
import org.jetbrains.compose.resources.Font

internal const val LAYOUT_PX_PER_POINT = 8f

private const val AUTOMATIC_WIDTH_SHARE = 0.5f

internal val textLayoutDensity = Density(LAYOUT_PX_PER_POINT, fontScale = 1f)

internal class TextLayouts(private val measurer: TextMeasurer, private val fontFamily: FontFamily) {
    private data class Key(
        val text: String,
        val italic: Boolean,
        val size: Float,
        val width: Float?,
        val pageWidth: Float,
        val underline: Boolean,
    )

    private class Entry(val key: Key, val layout: TextLayoutResult)

    private val entries = HashMap<Long, Entry>()

    fun layout(box: TextBox, pageWidth: Float): TextLayoutResult {
        val key = Key(box.text, box.italic, box.size, box.width, pageWidth, box.link != null)
        entries[box.id]?.takeIf { it.key == key }?.let { return it.layout }
        return measure(key).also { entries[box.id] = Entry(key, it) }
    }

    fun measuredSize(layout: TextLayoutResult): Size =
        Size(layout.size.width / LAYOUT_PX_PER_POINT, layout.size.height / LAYOUT_PX_PER_POINT)

    fun style(italic: Boolean, size: Float, underline: Boolean = false): TextStyle = TextStyle(
        fontFamily = fontFamily,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
        fontSynthesis = FontSynthesis.None,
        fontSize = size.sp,
        lineHeight = 1.2.em,
        textAlign = TextAlign.Left,
        textMotion = TextMotion.Animated,
        textDecoration = if (underline) TextDecoration.Underline else null,
    )

    fun constraints(width: Float?, pageWidth: Float): Constraints {
        val maxWidth = ((width ?: (pageWidth * AUTOMATIC_WIDTH_SHARE)) * LAYOUT_PX_PER_POINT).toInt().coerceAtLeast(1)
        return if (width == null) Constraints(maxWidth = maxWidth) else Constraints.fixedWidth(maxWidth)
    }

    private fun measure(key: Key): TextLayoutResult = measurer.measure(
        key.text, style(key.italic, key.size, key.underline), constraints = constraints(key.width, key.pageWidth),
        layoutDirection = LayoutDirection.Ltr, density = textLayoutDensity,
    )
}

@Composable
internal fun rememberTextLayouts(): TextLayouts {
    val roman = Font(Res.font.Edwin_Roman, style = FontStyle.Normal)
    val italic = Font(Res.font.Edwin_Italic, style = FontStyle.Italic)
    val measurer = rememberTextMeasurer()
    return remember(roman, italic, measurer) { TextLayouts(measurer, FontFamily(roman, italic)) }
}
