package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.coerceIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.ink.PagePlacement
import kotlin.math.ceil
import kotlin.math.max

private const val EMPTY_WIDTH_IN_SIZES = 2f

internal fun TextLayouts.typedRect(box: TextBox, page: PagePlacement): Rect {
    val measured = measuredSize(layout(box, page.pageSize.width))
    val width = if (box.text.isEmpty()) max(measured.width, EMPTY_WIDTH_IN_SIZES * box.size) else measured.width
    return shownRect(box, Size(width, measured.height), page.pageSize)
}

@Composable
internal fun TextEditor(
    box: TextBox,
    page: PagePlacement,
    layouts: TextLayouts,
    text: TextModeState,
) = key(box.id) {
    var cursor by rememberSaveable(stateSaver = CursorSaver) { mutableStateOf(TextRange(box.text.length)) }
    var value by remember { mutableStateOf(TextFieldValue(box.text, cursor.coerceIn(0, box.text.length))) }
    fun update(new: TextFieldValue) {
        value = new
        cursor = new.selection
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val request by text.cursorRequest.collectAsState()
    val selectRequest by text.selectRequest.collectAsState()
    val shown = layouts.typedRect(box.copy(text = value.text), page)
    fun TextLayoutResult.offsetAt(at: Offset) = getOffsetForPosition((page.toPage(at) - shown.topLeft) * LAYOUT_PX_PER_POINT)
    val tapReach = with(LocalDensity.current) { textReach().tap }
    SideEffect { text.typedRect = Rect(page.toScreen(shown.topLeft), page.toScreen(shown.bottomRight)).inflate(tapReach) }
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(request, layout) {
        val at = request ?: return@LaunchedEffect
        val measured = layout ?: return@LaunchedEffect
        update(value.copy(selection = TextRange(measured.offsetAt(at))))
        text.takeCursorRequest()
        keyboard?.show()
    }
    LaunchedEffect(selectRequest, layout) {
        val (from, to) = selectRequest ?: return@LaunchedEffect
        val measured = layout ?: return@LaunchedEffect
        update(value.copy(selection = TextRange(measured.offsetAt(from), measured.offsetAt(to))))
        text.takeSelectRequest()
        keyboard?.show()
    }
    LaunchedEffect(value.selection, layout, shown) {
        val measured = layout ?: return@LaunchedEffect
        val line = measured.getLineForOffset(value.selection.end.coerceIn(0, measured.layoutInput.text.length))
        val top = shown.top + measured.getLineTop(line) / LAYOUT_PX_PER_POINT
        val bottom = shown.top + measured.getLineBottom(line) / LAYOUT_PX_PER_POINT
        text.showCursorLine(Rect(shown.left, top, shown.right, bottom))
    }
    val constraints = layouts.constraints(box.width, page.pageSize.width).let { c ->
        if (value.text.isNotEmpty()) c
        else c.copy(minWidth = (EMPTY_WIDTH_IN_SIZES * box.size * LAYOUT_PX_PER_POINT).toInt().coerceAtMost(c.maxWidth))
    }
    val selectionColors = LocalTextSelectionColors.current
    CompositionLocalProvider(
        LocalDensity provides textLayoutDensity,
        LocalTextSelectionColors provides TextSelectionColors(Color.Transparent, selectionColors.backgroundColor),
    ) {
        KeyboardInput {
            BasicTextField(
                value = value,
                onValueChange = { new ->
                    update(new)
                    text.typing.value?.draft?.let { draft -> text.editDraft(draft.copy(text = new.text)) }
                },
                modifier = Modifier
                    .scaledAt(page.toScreen(shown.topLeft), page.scale / LAYOUT_PX_PER_POINT)
                    // The field clips an italic glyph's overhang, so its text is transparent and drawn here unclipped.
                    .drawBehind { layout?.let { drawText(it, color = Color(box.colour)) } }
                    .focusRequester(focus)
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    },
                textStyle = layouts.style(box.italic, box.size, box.link != null).copy(color = Color.Transparent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                cursorBrush = SolidColor(Color(box.colour)),
                onTextLayout = { layout = it },
            )
        }
    }
    // The field's own touch handling shows a cursor handle popup that catches touches, so no touch may reach it.
    Box(Modifier.fillMaxSize().pointerInput(Unit) {})
}

private val CursorSaver = listSaver<TextRange, Int>(
    save = { listOf(it.start, it.end) },
    restore = { TextRange(it[0], it[1]) },
)

private fun Modifier.scaledAt(topLeft: Offset, scale: Float) = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val width = constraints.constrainWidth(ceil(placeable.width * scale).toInt())
    val height = constraints.constrainHeight(ceil(placeable.height * scale).toInt())
    layout(width, height) {
        placeable.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
            translationX = topLeft.x
            translationY = topLeft.y
        }
    }
}
