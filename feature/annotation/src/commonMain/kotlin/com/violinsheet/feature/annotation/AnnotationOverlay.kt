package com.violinsheet.feature.annotation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.violinsheet.core.ink.InkLayer
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.feature.annotation.edit.EditPenLayer
import com.violinsheet.feature.annotation.edit.cover.CoverDraftOutline
import com.violinsheet.feature.annotation.edit.cover.CoverLayer
import com.violinsheet.feature.annotation.edit.symbol.SymbolLayer
import com.violinsheet.feature.annotation.edit.symbol.symbolSpace
import com.violinsheet.feature.annotation.text.TextLayer
import com.violinsheet.feature.annotation.text.TextPenLayer
import com.violinsheet.feature.annotation.text.linkAt
import com.violinsheet.feature.annotation.text.rememberTextLayouts
import com.violinsheet.feature.annotation.text.textReach
import com.violinsheet.feature.annotation.text.typedRect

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
    val textIds by viewModel.text.lasso.ids.collectAsState()
    val currentPlacements by rememberUpdatedState(placements)
    val currentBoxes by rememberUpdatedState(textBoxes)
    val currentTypingId by rememberUpdatedState(typing?.draft?.id)
    val linkReach = LocalDensity.current.textReach()
    SideEffect {
        viewModel.text.lasso.shown = { box -> currentPlacements.firstOrNull { it.pageIndex == box.pageIndex }?.let { textLayouts.typedRect(box, it) } }
        viewModel.text.links.press = { p -> linkAt(p, currentPlacements, currentBoxes, currentTypingId, linkReach, textLayouts::typedRect) }
    }
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.text.lasso.shown = null
            viewModel.text.links.press = null
        }
    }
    val misfit = misfitOf(toolState, selection, editSelection, textIds)
    val lassoOnAll = toolState.tool == Tool.Lasso && toolState.target == Target.All
    var editPenHeld by remember { mutableStateOf(false) }
    val editPenOnAll = lassoOnAll && (editPenHeld || editSelection != null && selection == null && textIds.isEmpty())
    val group = misfit?.let { viewModel.misfit.groupFrame(it, placements) }
    val density = LocalDensity.current
    val inkSelection = selection?.let { selected -> group?.asInkSelection(selected, density) ?: selected }
    val framePath = remember { Path() }
    val layerViews = rememberLayerViews(viewModel)
    val inkView = layerViews?.get(Layer.Ink)
    val editView = layerViews?.get(Layer.Edit)
    val textView = layerViews?.get(Layer.Text)
    LaunchedEffect(textView == LayerView.OutOfView) { if (textView == LayerView.OutOfView) viewModel.dismissLink() }
    Box(Modifier.fillMaxSize().misfitPen(viewModel.misfit, { currentPlacements }, viewModel::onPenDown)) {
        if (editView != null && editView != LayerView.OutOfView) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = editView.alpha() }) {
                CoverLayer(placements, covers, coverDrawing, editSelection, selectionColour, Modifier.fillMaxSize())
                SymbolLayer(placements, symbols, editSelection, symbolPlacing, slurStart, space, fadedSymbols, Modifier.fillMaxSize())
            }
        }
        CoverDraftOutline(placements, coverDrawing, selectionColour, Modifier.fillMaxSize())
        if (textView != null && textView != LayerView.OutOfView) {
            TextLayer(
                placements, textBoxes, typing?.draft?.id, textLayouts,
                Modifier.fillMaxSize().graphicsLayer { alpha = textView.alpha() },
            )
        }
        InkLayer(
            placements, strokes, tools.current(toolState.tool), tools.eraser, viewModel::addStrokes, viewModel,
            inkSelection, viewModel, selectionColour, viewModel::onPenDown,
            penEnabled = toolState.inkActive && !editPenOnAll, frameHandles = misfit == null,
            strokesShown = inkView != null && inkView != LayerView.OutOfView,
            alpha = if (inkView == LayerView.Shown || inkView == null) 1f else SEE_THROUGH_ALPHA,
            onEraseHover = viewModel::eraseHovered,
            modifier = Modifier.fillMaxSize(),
        )
        toolState.editTool?.takeIf { !lassoOnAll || editPenOnAll }?.let { tool ->
            EditPenLayer(
                placements, viewModel.edit, tool, editSelection, selectionColour, viewModel::onPenDown, tools.eraser,
                toolState.allTarget, { editPenHeld = it }, Modifier.fillMaxSize(), viewModel::eraseHovered,
            )
        }
        if (toolState.textActive) {
            TextPenLayer(
                placements, viewModel.text, textBoxes, textSelection, typing, textLayouts, selectionColour, viewModel::onPenDown,
                textView.alpha(), Modifier.fillMaxSize(),
            )
        }
        if (group != null && selection == null) {
            Canvas(Modifier.fillMaxSize()) { drawGroupFrame(group, selectionColour, framePath) }
        }
    }
}
