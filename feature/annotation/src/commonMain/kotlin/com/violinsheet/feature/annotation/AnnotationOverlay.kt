package com.violinsheet.feature.annotation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import com.violinsheet.core.ink.InkLayer
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.drawSelectionFrame
import com.violinsheet.feature.annotation.edit.EDIT_FRAME_GAP
import com.violinsheet.feature.annotation.edit.EditPenLayer
import com.violinsheet.feature.annotation.edit.cover.CoverLayer
import com.violinsheet.feature.annotation.edit.symbol.SymbolLayer
import com.violinsheet.feature.annotation.edit.symbol.symbolSpace
import com.violinsheet.feature.annotation.text.TextLayer
import com.violinsheet.feature.annotation.text.TextPenLayer
import com.violinsheet.feature.annotation.text.rememberTextLayouts

@Composable
fun AnnotationOverlay(viewModel: AnnotationViewModel, placements: List<PagePlacement>) {
    val toolState by viewModel.toolState.collectAsState()
    val strokes by viewModel.strokes.collectAsState()
    val tools by viewModel.tools.collectAsState()
    val selection by viewModel.selection.collectAsState()
    val symbols by viewModel.symbols.collectAsState()
    val covers by viewModel.covers.collectAsState()
    val coverDrawing by viewModel.coverDrawing.collectAsState()
    val fadedSymbols by viewModel.fadedSymbols.collectAsState()
    val editSelection by viewModel.editSelection.collectAsState()
    val symbolPlacing by viewModel.symbolPlacing.collectAsState()
    val slurStart by viewModel.slurStart.collectAsState()
    val pageSpaces by viewModel.pageSpaces.collectAsState()
    val sheetScale by viewModel.sheetScale.collectAsState()
    val textBoxes by viewModel.text.boxes.collectAsState()
    val typing by viewModel.text.typing.collectAsState()
    val textSelection by viewModel.text.selection.collectAsState()
    val textLayouts = rememberTextLayouts()
    val space = remember(pageSpaces, sheetScale) { { page: Int -> symbolSpace(pageSpaces, sheetScale, page) } }
    val selectionColour = MaterialTheme.colorScheme.primary
    val shownPages = remember(placements) { placements.associate { it.pageIndex to it.pageSize } }
    LaunchedEffect(shownPages) { viewModel.onVisiblePages(shownPages) }
    val misfit = misfitOf(toolState, selection, editSelection)
    val currentPlacements by rememberUpdatedState(placements)
    val framePath = remember { Path() }
    Box(Modifier.fillMaxSize().misfitPen(viewModel.misfit, { currentPlacements }, viewModel::onPenDown)) {
        CoverLayer(placements, covers, coverDrawing, editSelection, selectionColour, Modifier.fillMaxSize())
        SymbolLayer(placements, symbols, editSelection, symbolPlacing, slurStart, space, fadedSymbols, Modifier.fillMaxSize())
        TextLayer(placements, textBoxes, typing?.draft?.id, textLayouts, Modifier.fillMaxSize())
        InkLayer(
            placements, strokes, tools.current(toolState.tool), tools.eraser, viewModel::addStrokes, viewModel,
            selection, viewModel, selectionColour, viewModel::onPenDown,
            penEnabled = toolState.inkActive, frameHandles = misfit != Misfit.Ink, modifier = Modifier.fillMaxSize(),
        )
        toolState.editTool?.let { tool ->
            EditPenLayer(placements, viewModel.edit, tool, editSelection, selectionColour, viewModel::onPenDown, Modifier.fillMaxSize())
        }
        if (toolState.textActive) {
            TextPenLayer(
                placements, viewModel.text, textBoxes, textSelection, typing, textLayouts, selectionColour, viewModel::onPenDown,
                Modifier.fillMaxSize(),
            )
        }
        if (misfit == Misfit.Edit) {
            Canvas(Modifier.fillMaxSize()) {
                val selected = editSelection ?: return@Canvas
                val page = placements.firstOrNull { it.pageIndex == selected.pageIndex } ?: return@Canvas
                drawSelectionFrame(
                    selected.frame, selected.preview, page, selectionColour, framePath,
                    rotatable = false, handles = false, gap = EDIT_FRAME_GAP,
                )
            }
        }
    }
}
