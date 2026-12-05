package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.feature.annotation.Tool
import com.violinsheet.feature.annotation.UndoStack
import com.violinsheet.feature.annotation.edit.symbol.SymbolColours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val AUTOSAVE_MILLIS = 500L
private const val FIRST_LINE_CENTRE = 0.6f

internal class TextModeState(
    private val sheetId: Long,
    private val repository: SymbolRepository,
    private val history: UndoStack,
    private val tool: () -> Tool,
    private val clearOthers: () -> Unit,
    private val scope: CoroutineScope,
    private val watch: (Deferred<Unit>) -> Unit,
    private val newId: () -> Long,
    staffSpace: (pageIndex: Int) -> Float,
    settings: SettingsStore,
    colours: SymbolColours,
) {
    private val _boxes = MutableStateFlow(emptyList<TextBox>())
    val boxes: StateFlow<List<TextBox>> = _boxes.asStateFlow()

    private val _selection = MutableStateFlow<Long?>(null)
    val selection: StateFlow<Long?> = _selection.asStateFlow()

    private val changedHere = HashSet<Long>()

    private var visiblePages = emptySet<Int>()

    val lasso = TextLassoSelection(boxes, { visiblePages }, ::replace, ::show)

    private var drag: TextDrag? = null

    val style = TextStyle(this, settings, colours, staffSpace, scope)

    val links = TextLinks(this, settings, scope)

    val busy: Boolean get() = drag != null || style.busy

    private val _typing = MutableStateFlow<TextTyping?>(null)
    val typing: StateFlow<TextTyping?> = _typing.asStateFlow()

    var typedRect: Rect? = null

    private val _cursorRequest = MutableStateFlow<Offset?>(null)
    val cursorRequest: StateFlow<Offset?> = _cursorRequest.asStateFlow()

    private val _selectRequest = MutableStateFlow<Pair<Offset, Offset>?>(null)
    val selectRequest: StateFlow<Pair<Offset, Offset>?> = _selectRequest.asStateFlow()

    private val _cursorLine = MutableStateFlow<Rect?>(null)
    val cursorLine: StateFlow<Rect?> = _cursorLine.asStateFlow()

    private var loaded = false
    private var releaseReads: (() -> Unit)? = null
    private var written: TextBox? = null
    private var autosave: Job? = null

    fun load() {
        scope.launch {
            val saved = repository.textBoxes(sheetId).filter { it.id !in changedHere }
            _boxes.update { here -> (saved + here).sortedBy { it.id } }
            loaded = true
            if (_typing.value != null) holdReads()
        }
    }

    fun startTyping(box: TextBox) {
        endTyping()
        val before = _boxes.value.firstOrNull { it.id == box.id }
        changedHere += box.id
        _boxes.update { list -> (list.filter { it.id != box.id } + box).sortedBy { it.id } }
        written = before
        _typing.value = TextTyping(before, box)
        if (loaded) holdReads()
        clearOthers()
        _selection.value = box.id
        if (box != before) scheduleSave(box)
    }

    fun editDraft(draft: TextBox) {
        val now = _typing.value ?: return
        if (draft.id != now.draft.id || draft == now.draft) return
        _typing.value = now.copy(draft = draft)
        _boxes.update { list -> list.map { if (it.id == draft.id) draft else it } }
        scheduleSave(draft)
    }

    fun endTyping() {
        val (before, draft) = _typing.value ?: return
        _typing.value = null
        autosave?.cancel()
        autosave = null
        typedRect = null
        _cursorRequest.value = null
        _selectRequest.value = null
        _cursorLine.value = null
        when {
            draft.text.isBlank() && before == null -> {
                _boxes.update { list -> list.filter { it.id != draft.id } }
                if (written != null) watch(repository.replaceTextBoxes(sheetId, listOf(draft.id), emptyList()))
            }
            draft.text.isBlank() -> replace(listOf(before!!), emptyList())
            draft == before -> if (written != before) save(before)
            else -> replace(listOfNotNull(before), listOf(draft))
        }
        if (_boxes.value.none { it.id == draft.id } && _selection.value == draft.id) _selection.value = null
        written = null
        releaseReads?.invoke()
        releaseReads = null
    }

    fun requestCursor(position: Offset): Boolean {
        if (_typing.value == null || typedRect?.contains(position) != true) return false
        _cursorRequest.value = position
        return true
    }

    fun takeCursorRequest() {
        _cursorRequest.value = null
    }

    fun requestSelection(from: Offset, to: Offset): Boolean {
        if (_typing.value == null || typedRect?.contains(from) != true) return false
        _selectRequest.value = from to to
        return true
    }

    fun takeSelectRequest() {
        _selectRequest.value = null
    }

    fun showCursorLine(line: Rect) {
        if (_typing.value != null) _cursorLine.value = line
    }

    internal var fingerPress: ((Offset) -> TextPress?)? = null

    fun fingerTap(position: Offset): Boolean {
        val at = fingerPress?.invoke(position) ?: return false
        penTap(at.page.pageIndex, at.point, at.id)
        return true
    }

    fun penTap(pageIndex: Int, point: Offset, hit: Long?) {
        val selected = selectedBox()
        when {
            hit != null && _typing.value == null && selected?.id == hit -> {
                if (selected.pageIndex in visiblePages) startTyping(selected)
            }
            hit != null -> {
                if (_typing.value?.draft?.id != hit) endTyping()
                select(hit)
            }
            _typing.value != null || _selection.value != null -> clearSelection()
            else -> startTyping(newBox(pageIndex, point))
        }
    }

    fun penDragFromPage() = clearSelection()

    fun penDoubleTap(id: Long) {
        if (_typing.value?.draft?.id == id) return
        endTyping()
        val box = _boxes.value.firstOrNull { it.id == id } ?: return
        if (box.pageIndex in visiblePages) startTyping(box)
    }

    fun startDrag(id: Long, grip: TextGrip, shown: Rect, page: Size, start: Offset): Boolean {
        endTyping()
        select(id)
        val box = selectedBox()?.takeIf { it.id == id } ?: return false
        drag = TextDrag(box, shown, page, grip, start)
        return true
    }

    fun dragTo(point: Offset) {
        val now = drag ?: return
        show(now.at(point))
    }

    fun endDrag() {
        val now = drag ?: return
        drag = null
        val after = _boxes.value.firstOrNull { it.id == now.before.id } ?: return
        replace(listOf(now.before), listOf(after))
    }

    fun cancelDrag() {
        val now = drag ?: return
        drag = null
        show(now.before)
    }

    fun show(box: TextBox) = _boxes.update { list -> list.map { if (it.id == box.id) box else it } }

    private fun newBox(pageIndex: Int, point: Offset): TextBox {
        val size = style.newBoxSize(pageIndex)
        val next = style.next.value
        return TextBox(
            newId(), pageIndex, point.x, point.y - FIRST_LINE_CENTRE * size, width = null, text = "",
            italic = next.italic, size = size, colour = next.colour,
        )
    }

    private fun holdReads() {
        if (releaseReads == null) releaseReads = repository.holdReads(sheetId)
    }

    private fun scheduleSave(draft: TextBox) {
        autosave?.cancel()
        autosave = scope.launch {
            delay(AUTOSAVE_MILLIS)
            save(draft)
        }
    }

    private fun save(box: TextBox) {
        if (box.text.isBlank() || box == written) return
        written = box
        watch(repository.replaceTextBoxes(sheetId, listOf(box.id), listOf(box)))
    }

    fun select(id: Long) {
        val box = _boxes.value.firstOrNull { it.id == id } ?: return
        if (box.pageIndex !in visiblePages) return
        clearOthers()
        _selection.value = id
    }

    fun clearSelection() {
        endTyping()
        _selection.value = null
    }

    fun deleteSelection() {
        endTyping()
        val box = selectedBox() ?: return
        clearSelection()
        replace(listOf(box), emptyList())
    }

    fun replace(before: List<TextBox>, after: List<TextBox>) {
        if (before == after) return
        history.perform(ReplaceTextBoxes(before, after, this))
    }

    fun onVisiblePages(pages: Set<Int>) {
        visiblePages = pages
        if (selectedBox()?.let { it.pageIndex !in pages } == true) clearSelection()
        lasso.onVisiblePages(pages)
    }

    fun swap(out: List<TextBox>, into: List<TextBox>) {
        val outIds = out.mapTo(HashSet()) { it.id }
        changedHere += outIds
        val intoIds = into.mapTo(HashSet()) { it.id }
        changedHere += intoIds
        _boxes.update { list -> (list.filter { it.id !in outIds && it.id !in intoIds } + into).sortedBy { it.id } }
        watch(repository.replaceTextBoxes(sheetId, outIds.toList(), into))
    }

    fun reselect(back: List<TextBox>) {
        when (tool()) {
            Tool.Lasso -> lasso.reselect(back)
            Tool.Text -> back.singleOrNull()?.let { select(it.id) }
            Tool.Pen, Tool.Highlighter, Tool.Symbol, Tool.Cover, Tool.Eraser -> Unit
        }
    }

    fun selectedBox(): TextBox? = _selection.value?.let { id -> _boxes.value.firstOrNull { it.id == id } }
}
