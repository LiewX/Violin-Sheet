package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolScaleRepository
import com.violinsheet.feature.annotation.edit.EditInput
import com.violinsheet.feature.annotation.edit.EditSelecting
import com.violinsheet.feature.annotation.edit.EditTools
import com.violinsheet.feature.annotation.edit.cover.CoverDraft
import com.violinsheet.feature.annotation.edit.cover.CoverSampling
import com.violinsheet.feature.annotation.edit.symbol.PendingStart
import com.violinsheet.feature.annotation.edit.symbol.SymbolColours
import com.violinsheet.feature.annotation.edit.symbol.SymbolEditing
import com.violinsheet.feature.annotation.edit.symbol.SymbolPalette
import com.violinsheet.feature.annotation.edit.symbol.SymbolScales
import com.violinsheet.feature.annotation.edit.EditSelection
import com.violinsheet.feature.annotation.edit.symbol.symbolSpace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Edit mode on one open Sheet: its toolbar choices (kept only while the Sheet is open), the Symbol colours and the
 * Symbols with their selection. [watch] flags a failed save; [history] is the Sheet's undo stack.
 */
internal class EditModeState(
    private val sheetId: Long,
    private val symbolRepository: SymbolRepository,
    settings: SettingsStore,
    history: UndoStack,
    toolState: StateFlow<ToolState>,
    newStrokeId: () -> Long,
    private val scope: CoroutineScope,
    private val watch: (Deferred<Unit>) -> Unit,
    /** Stored staff spaces and Sheet factor. */
    scaleRepository: SymbolScaleRepository,
    detectStaffSpace: suspend (pageIndex: Int, pageSize: Size) -> Float?,
    samplePaper: suspend (pageIndex: Int, pageSize: Size, rect: Rect) -> Int,
    tapCycle: TapCycle,
    allTap: (pageIndex: Int, point: Offset, reach: Float) -> Unit,
) {
    private val _editTools = MutableStateFlow(EditTools())

    /** Edit mode's toolbar choices, kept only while this Sheet is open. */
    val editTools: StateFlow<EditTools> = _editTools.asStateFlow()

    val symbolColours = SymbolColours(settings, scope)

    /** The Symbol palette and the colour Symbols are placed in. */
    val symbolColour: StateFlow<SymbolPalette> = symbolColours.state

    private val _pageSpaces = MutableStateFlow(emptyMap<Int, Float>())

    /** The known staff spaces of this Sheet's Pages (Page points per staff space); a Page not in it has the standard one. */
    val pageSpaces: StateFlow<Map<Int, Float>> = _pageSpaces.asStateFlow()

    private val _sheetScale = MutableStateFlow(1f)

    /** The Sheet's factor on every Page's staff space (1 = 100%). */
    val sheetScale: StateFlow<Float> = _sheetScale.asStateFlow()

    /** Page [pageIndex]'s Symbol scale: the Page points per staff space its Symbols are sized at. */
    fun symbolSpace(pageIndex: Int): Float = symbolSpace(_pageSpaces.value, _sheetScale.value, pageIndex)

    private val symbolEditing = SymbolEditing(
        history, { toolState.value.tool }, { toolState.value.editTool }, editTools,
        { remove, add, removeCovers, addCovers -> watch(symbolRepository.replace(sheetId, remove, add, removeCovers, addCovers)) },
        newStrokeId, { symbolColours.state.value.current }, ::symbolSpace,
        CoverSampling(scope, samplePaper) { symbolRepository.holdReads(sheetId) }, tapCycle, { toolState.value.allTarget }, allTap,
    )

    private val coverEditing = symbolEditing.coverEditing

    private val scales = SymbolScales(sheetId, scaleRepository, detectStaffSpace, scope, ::setPageSpaces, ::scaleLoaded)

    /** The slider has set the factor since the Sheet opened: the stored one, loading later, must not undo that. */
    private var scaleSet = false

    private fun scaleLoaded(scale: Float) {
        if (!scaleSet) applySheetScale(scale)
    }

    /**
     * The Pages' staff spaces are now [spaces]: Symbols already placed resize, and a selection's frame follows. A space
     * that isn't a positive number is left out (that Page keeps the standard size).
     */
    fun setPageSpaces(spaces: Map<Int, Float>) {
        _pageSpaces.value = spaces.filterValues { it > 0f && it.isFinite() }
        symbolEditing.spaceChanged()
    }

    /** The Sheet's factor is now [scale]: every Symbol resizes, and a selection's frame follows. Ignores a non-positive one. */
    fun setSheetScale(scale: Float) {
        if (applySheetScale(scale)) scaleSet = true
    }

    private fun applySheetScale(scale: Float): Boolean {
        if (!(scale > 0f && scale.isFinite())) return false
        _sheetScale.value = scale
        symbolEditing.spaceChanged()
        return true
    }

    /** The slider let go: saves the Sheet's factor for the next open (not an undo step). */
    fun saveSheetScale() = watch(scales.save(_sheetScale.value))

    /** The Symbol tool's swatch picked [argb]: new Symbols are placed in it, and a selected Symbol takes it (one undo step). */
    fun pickSymbolColour(argb: Int) {
        symbolColours.pick(argb)
        symbolEditing.recolourSelection(argb)
    }

    /** Save in the Symbol colour panel [panel]: adds or replaces a palette colour; an added colour also recolours a selected Symbol. */
    fun saveSymbolColour(panel: Panel, argb: Int) {
        symbolColours.save(panel, argb)
        if (panel == Panel.AddColour) symbolEditing.recolourSelection(argb)
    }

    /** The Symbols on screen, sorted by id (the last on top); Symbols of a kind this version doesn't know are left out. */
    val symbols: StateFlow<List<Symbol>> = symbolEditing.symbols
    val editSelection: StateFlow<EditSelection?> = symbolEditing.selection

    /** The Symbol being placed (pen down, not lifted yet): drawn on top, not saved. */
    val symbolPlacing: StateFlow<Symbol?> = symbolEditing.placing

    /** A slur's start after its first tap: drawn as a dot, not saved. */
    val slurStart: StateFlow<PendingStart?> = symbolEditing.pendingStart

    val covers: StateFlow<List<Cover>> = coverEditing.covers

    val coverDrawing: StateFlow<CoverDraft?> = coverEditing.draft

    val fadedSymbols: StateFlow<Set<Long>> = coverEditing.faded

    /**
     * Edit mode's pen input. A separate object rather than methods of the ViewModel: its dragTo, endErase,
     * deleteSelection and clearSelection would clash with LassoInput's and EraseInput's.
     */
    val edit: EditInput = symbolEditing

    val selecting: EditSelecting get() = symbolEditing.selecting

    /** A Symbol gesture is in progress that is not in the history yet. */
    val busy: Boolean get() = symbolEditing.busy

    fun beginSymbolErase() = symbolEditing.beginEraseAny()

    /**
     * Loads the saved Symbols (those placed before the load finishes are kept: placedHere in SymbolEditing), and starts
     * finding the Pages' staff spaces.
     */
    fun load() {
        scope.launch {
            symbolEditing.loaded(symbolRepository.symbols(sheetId))
            coverEditing.loaded(symbolRepository.covers(sheetId))
        }
        scales.start()
    }

    fun setEditTools(tools: EditTools) {
        val kindChanged = tools.group != _editTools.value.group || tools.kind != _editTools.value.kind
        _editTools.value = tools
        // After the write: kindChanged reads the new tool.
        if (kindChanged) symbolEditing.kindChanged(tools.group)
    }

    /** The Pages on screen are [pages] (sizes in points): a Page shown for the first time gets its staff space detected. */
    fun onVisiblePages(pages: Map<Int, Size>) {
        symbolEditing.onVisiblePages(pages)
        scales.pagesShown(pages)
    }

    fun copied(): Pair<List<Symbol>, List<Cover>> {
        val coverIds = editSelection.value?.coverIds.orEmpty().toHashSet()
        return selecting.selectedSymbols().map(selecting::drawn) to covers.value.filter { it.id in coverIds }
    }

    fun paste(symbols: List<Symbol>, covers: List<Cover>, pageSize: Size, wrap: (Command) -> Command) =
        symbolEditing.paste(symbols, covers, pageSize, wrap)

    fun deleteSelection() = symbolEditing.deleteSelection()

    fun clearSelection() = symbolEditing.clearSelection()

    fun clearKeepingCycle() = symbolEditing.clearKeepingCycle()

    val dragging: Boolean get() = symbolEditing.dragging

    fun moveSelection(pageIndex: Int, point: Offset, pageSize: Size): Boolean = symbolEditing.moveSelection(pageIndex, point, pageSize)

    val dragBox: Rect? get() = symbolEditing.dragBox

    fun endMove(upPoint: Offset, moved: Boolean, cancelled: Boolean, group: UndoStack.Group?) = symbolEditing.endMove(upPoint, moved, cancelled, group)

    /** The Edit selection's Symbols take the colour [argb], as one undo step (none if they all have it). #14 adds the swatches. */
    fun recolourSymbols(argb: Int) = symbolEditing.recolourSelection(argb)
}
