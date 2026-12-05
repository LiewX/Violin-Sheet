package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.data.text.TextBox
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.violinsheet.core.data.ink.InkRepository
import com.violinsheet.core.data.layer.LayerSwitchStore
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolScaleRepository
import com.violinsheet.core.ink.DragKind
import com.violinsheet.core.ink.EraseInput
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.LassoInput
import com.violinsheet.core.ink.Selection
import com.violinsheet.core.ink.strokeIds
import com.violinsheet.feature.annotation.edit.EditInput
import com.violinsheet.feature.annotation.edit.EditTools
import com.violinsheet.feature.annotation.edit.cover.CoverDraft
import com.violinsheet.feature.annotation.edit.symbol.PendingStart
import com.violinsheet.feature.annotation.edit.symbol.SymbolPalette
import com.violinsheet.feature.annotation.edit.EditSelection
import com.violinsheet.feature.annotation.text.TextModeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * One open Sheet's Annotations, its undo history and the toolbar's current choices. Strokes are held in memory while
 * the Sheet is open and each change is saved at once (autosave) by [InkRepository], whose queue outlives the screen.
 * The history goes with this ViewModel when the Sheet closes (SPECS: Layers, undo and saving).
 */
class AnnotationViewModel(
    private val sheetId: Long,
    private val ink: InkRepository,
    private val symbolRepository: SymbolRepository,
    private val settings: SettingsStore,
    private val eraserMemory: EraserMemory,
    /** Stored staff spaces and Sheet factor for Symbol sizes. */
    scaleRepository: SymbolScaleRepository,
    /** Page `pageIndex`'s staff space in Page points, or null for no staff (see SymbolScales). */
    detectStaffSpace: suspend (pageIndex: Int, pageSize: Size) -> Float?,
    samplePaper: suspend (pageIndex: Int, pageSize: Size, rect: Rect) -> Int = { _, _, _ -> 0xFFFFFFFF.toInt() },
    layerStore: LayerSwitchStore? = null,
    /** Gives the id of a placed Symbol, a pasted stroke, or a piece that can't keep its stroke's place (pieceIds). */
    private val newStrokeId: () -> Long = strokeIds::next,
) : ViewModel(), EraseInput, LassoInput {
    internal val history = UndoStack()

    /** Whether the history has a step to undo. The toolbar's Undo is also enabled while a slur's or hairpin's first tap waits ([slurStart]). */
    val canUndo: StateFlow<Boolean> = history.canUndo
    val canRedo: StateFlow<Boolean> = history.canRedo

    private val toolsState = InkToolsState(settings, eraserMemory, viewModelScope)

    /** The toolbar's choices: see InkToolsState for which last only while this Sheet is open. */
    val tools: StateFlow<InkTools> = toolsState.tools

    private val _saveFailed = MutableStateFlow(false)

    /** A change couldn't be saved: the screen shows it, but reopening the Sheet wouldn't. */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private val _toolState = MutableStateFlow(ToolState())
    val toolState: StateFlow<ToolState> = _toolState.asStateFlow()

    private val tapCycle = TapCycle()

    private val inkState = InkModeState(sheetId, ink, history, tools, { toolState.value.tool == Tool.Lasso }, newStrokeId, ::watch, tapCycle)
    private val lasso = inkState.lasso
    val strokes: StateFlow<List<InkStroke>> = inkState.strokes
    val selection: StateFlow<Selection?> = inkState.selection

    private val editState: EditModeState = EditModeState(
        sheetId, symbolRepository, settings, history, toolState, newStrokeId, viewModelScope, ::watch, scaleRepository,
        detectStaffSpace, samplePaper, tapCycle,
    ) { pageIndex, point, reach -> all.tapAt(pageIndex, point, reach, reach, reach) }

    private val clipboard = Clipboard(history, strokes, lasso, editState, newStrokeId)

    /** Something has been copied, so Paste has something to do. */
    val canPaste: StateFlow<Boolean> = clipboard.canPaste

    internal val text = TextModeState(
        sheetId, symbolRepository, history, { toolState.value.tool },
        { lasso.clearSelection(); editState.clearSelection() }, viewModelScope, ::watch, newStrokeId, editState::symbolSpace,
        settings, editState.symbolColours,
    )

    internal val misfit: MisfitEditing = MisfitEditing(toolState, history, lasso, editState, { text.lasso }) { pageIndex, point, inkReach, near ->
        all.tapAt(pageIndex, point, inkReach, near, near)
    }

    internal val layers = LayerState(sheetId, layerStore, viewModelScope, ::watch)

    private val erasing = TargetErasing(history, inkState, editState, { toolState.value.allTarget }) {
        layers.wake(setOf(Layer.Ink, Layer.Edit))
    }

    internal val erasingAll: StateFlow<Boolean> = erasing.erasingAll

    private val layerActions = LayerActions(
        layers, toolState, erasingAll,
        { selectedLayers(selection.value, editSelection.value, text.lasso.ids.value, text.selection.value, text.typing.value?.draft?.id) },
        ::clearSelection, ::change, { _toolState.value = it },
    )

    private val all = AllTarget(toolState, history, lasso, strokes, tools, editState, text, misfit, tapCycle)

    private val historyActions = HistoryActions(history, all, clipboard, inkState, editState, text) { gestureRunning }

    /** Edit mode's toolbar choices, kept only while this Sheet is open. */
    val editTools: StateFlow<EditTools> = editState.editTools

    /** The Symbol palette and the colour Symbols are placed in. */
    val symbolColour: StateFlow<SymbolPalette> = editState.symbolColour

    /** The Symbol tool's swatch picked [argb]: new Symbols are placed in it, and a selected Symbol takes it (one undo step). */
    fun pickSymbolColour(argb: Int) {
        if (misfit.current == null) editState.pickSymbolColour(argb)
    }

    /** Save in the Symbol colour panel [panel]: adds or replaces a palette colour; an added colour also recolours a selected Symbol. */
    fun saveSymbolColour(panel: Panel, argb: Int) = editState.saveSymbolColour(panel, argb)

    /** The Symbols on screen, sorted by id (the last on top); Symbols of a kind this version doesn't know are left out. */
    val symbols: StateFlow<List<Symbol>> = editState.symbols
    val editSelection: StateFlow<EditSelection?> = editState.editSelection

    /** The Symbol being placed (pen down, not lifted yet): drawn on top, not saved. */
    val symbolPlacing: StateFlow<Symbol?> = editState.symbolPlacing

    /** A slur's start after its first tap: drawn as a dot, not saved. */
    internal val slurStart: StateFlow<PendingStart?> = editState.slurStart

    val covers: StateFlow<List<Cover>> = editState.covers

    val coverDrawing: StateFlow<CoverDraft?> = editState.coverDrawing

    val fadedSymbols: StateFlow<Set<Long>> = editState.fadedSymbols

    /** Edit mode's pen input: see [EditModeState.edit]. */
    val edit: EditInput = all.editInput(erasing.editInput({ tools.value.eraser }, ::clearSelection))

    /** For the overlay's Symbol sizes: see [EditModeState.pageSpaces] and [EditModeState.sheetScale]. */
    internal val pageSpaces: StateFlow<Map<Int, Float>> = editState.pageSpaces
    internal val sheetScale: StateFlow<Float> = editState.sheetScale

    internal fun setPageSpaces(spaces: Map<Int, Float>) = editState.setPageSpaces(spaces)

    internal fun setSheetScale(scale: Float) = editState.setSheetScale(scale)

    internal fun saveSheetScale() = editState.saveSheetScale()

    init {
        inkState.load(viewModelScope)
        editState.load()
        text.load()
        layers.load()
        text.links.hidden = layerActions::textOutOfView
        for (other in listOf(selection, editSelection)) {
            viewModelScope.launch { other.collect { if (other.value != null) text.clearSelection() } }
        }
    }

    fun pickTool(tool: Tool) = change(toolState.value.picked(tool))

    fun tapTool(tool: Tool) = change(toolState.value.tapped(tool))

    fun setTarget(target: Target) {
        val now = toolState.value
        if (now.tool == Tool.Eraser || now.tool == Tool.Lasso) change(now.copy(target = target))
    }

    private fun change(state: ToolState) {
        if (state == toolState.value) return
        clearSelection()
        _toolState.value = state
        layers.setHover(false)
        layers.wake(state.usedLayers(false))
    }

    fun setLayerShown(layer: Layer, shown: Boolean) = layerActions.setShown(layer, shown)

    fun eraseHovered(held: Boolean) = layerActions.eraseHovered(held)

    fun setEditTools(tools: EditTools) = editState.setEditTools(tools)

    /** A pen gesture is in progress that is not in the history yet: undo, redo and paste wait for the lift. */
    private val gestureRunning: Boolean get() = inkState.busy || editState.busy || text.busy

    private val fingerTap = FingerTap(text, { gestureRunning }, ::clearSelection) { layers.wake(setOf(Layer.Text)) }

    /** The toolbar now shows [tools]; with [save] off (a preset slider mid-drag) its app-wide changes wait for the release. */
    fun setTools(tools: InkTools, save: Boolean = true) = toolsState.set(tools, save)

    /** The Pages on screen are now [pages], each with its size in Page points (a page turn): a selection on a Page no longer shown ends. */
    fun onVisiblePages(pages: Map<Int, Size>) {
        lasso.onVisiblePages(pages)
        editState.onVisiblePages(pages)
        text.onVisiblePages(pages.keys)
        clipboard.onVisiblePages(pages)
    }

    /** The pen went down on Page [pageIndex], with any tool: Paste goes there. */
    fun onPenDown(pageIndex: Int) {
        layers.wake(toolState.value.usedLayers(false))
        clipboard.onPenDown(pageIndex)
    }

    fun copySelection() {
        if (misfit.current == null) clipboard.copy()
    }

    fun paste() = historyActions.paste()

    override fun lassoDone(pageIndex: Int, pagePoints: List<Offset>) = all.inkLoop(pageIndex, pagePoints)

    override fun tapAt(pageIndex: Int, pagePoint: Offset, slop: Float, near: Float) = all.inkTap(pageIndex, pagePoint, slop, near)

    override fun penDownOutside() {
        editState.clearKeepingCycle()
        text.lasso.clear()
        lasso.penDownOutside()
    }

    /** Selects the strokes [ids] on Page [pageIndex], framed by their ink box; clears the selection if none is there. */
    fun select(pageIndex: Int, ids: Collection<Long>) = lasso.select(pageIndex, ids)

    override fun beginDrag(kind: DragKind, pagePoint: Offset, pageSize: Size) = lasso.beginDrag(kind, pagePoint, pageSize)

    override fun dragTo(pagePoint: Offset) = lasso.dragTo(pagePoint)

    override fun endDrag(cancelled: Boolean) = lasso.endDrag(cancelled)

    override fun deleteSelection() = all.delete()

    /** The Edit selection's Symbols take the colour [argb], as one undo step (none if they all have it). */
    fun recolourSymbols(argb: Int) {
        if (misfit.current == null) editState.recolourSymbols(argb)
    }

    override fun clearSelection() = all.clear()

    val isTyping: Boolean get() = text.typing.value != null

    fun onFingerTap(atEdge: Boolean = false, position: Offset = Offset.Unspecified): Boolean =
        fingerTap.tap(atEdge, position)

    fun linkAt(position: Offset): TextBox? = fingerTap.linkAt(position)

    fun dismissLink() = text.links.dismiss()

    /** One drawn stroke, as [parts]: one per Page it ran over (InkStroke.splitAtPages). One undo step takes them all. */
    fun addStrokes(parts: List<InkStroke>) = inkState.addStrokes(parts)

    fun undo() = historyActions.undo()

    fun redo() = historyActions.redo()

    override fun beginErase(eraser: Eraser) {
        // The side button may erase selected strokes, which would leave the selection pointing at nothing.
        if (!history.groupOpen) clearSelection()
        erasing.begin(eraser)
    }

    override fun eraseAt(pageIndex: Int, at: Offset) = erasing.at(pageIndex, at)

    override fun eraserOffPage() = erasing.offPage()

    override fun endErase(cancelled: Boolean) = erasing.end(cancelled)

    override fun onCleared() = text.endTyping()

    /** Flags [saveFailed] if the queued write fails. The write itself runs on even after this ViewModel is gone. */
    private fun watch(write: Deferred<Unit>) {
        write.invokeOnCompletion { e -> if (e != null && e !is CancellationException) _saveFailed.value = true }
    }
}
