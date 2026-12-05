package com.violinsheet.feature.annotation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.violinsheet.feature.annotation.edit.CoverSlot
import com.violinsheet.feature.annotation.edit.SymbolColourPanel
import com.violinsheet.feature.annotation.edit.SymbolGroupPanel
import com.violinsheet.feature.annotation.edit.SymbolSlot
import com.violinsheet.feature.annotation.edit.symbol.SymbolScalePanel
import com.violinsheet.feature.annotation.edit.symbol.ringedColour
import com.violinsheet.feature.annotation.text.LinkBar
import com.violinsheet.feature.annotation.text.LinkPanel
import com.violinsheet.feature.annotation.text.TextSizePanel
import com.violinsheet.feature.annotation.text.TextSlot
import com.violinsheet.feature.annotation.text.TextSlotState
import com.violinsheet.feature.annotation.text.slotState
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The bar keeps this far from each side of the screen; on a narrow screen its slot gives way (design §6). */
private val SCREEN_GUTTER = 16.dp

private val LAYERS_DOT = Color(0xFFF2B8B5)

/** [panel] is shared with the screen, whose pen touches and finger taps or page turns close it (see ToolPanelState). */
@Composable
fun AnnotationBar(viewModel: AnnotationViewModel, panel: ToolPanelState, onBarHeight: (Int) -> Unit = {}) {
    val toolState by viewModel.toolState.collectAsState()
    val tools by viewModel.tools.collectAsState()
    val editTools by viewModel.editTools.collectAsState()
    val saveFailed by viewModel.saveFailed.collectAsState()
    val undoSteps by viewModel.canUndo.collectAsState()
    // Undo also cancels a slur's or hairpin's first tap (SPECS, Edit mode → Placing).
    val firstTapWaits by remember(viewModel) { viewModel.slurStart.map { it != null }.distinctUntilChanged() }
        .collectAsState(initial = false)
    val typingWaits by remember(viewModel) { viewModel.text.typing.map { it?.takesBack == true }.distinctUntilChanged() }
        .collectAsState(initial = false)
    val canUndo = undoSteps || firstTapWaits || typingWaits
    val typingRecords by remember(viewModel) {
        viewModel.text.typing.map { it != null && it.takesBack && !it.dropsOnly }.distinctUntilChanged()
    }.collectAsState(initial = false)
    val redoSteps by viewModel.canRedo.collectAsState()
    val canRedo = redoSteps && !typingRecords
    // Only whether there is a selection, so the bar doesn't recompose on every drag event.
    val hasEditSelection by remember(viewModel) { viewModel.editSelection.map { it != null }.distinctUntilChanged() }
        .collectAsState(initial = false)
    val lassoEnabled by remember(viewModel) {
        combine(
            viewModel.toolState, viewModel.selection, viewModel.editSelection, viewModel.text.lasso.ids, viewModel.canPaste, ::lassoEnabled,
        ).distinctUntilChanged()
    }.collectAsState(initial = LassoEnabled())
    val symbolColour by viewModel.symbolColour.collectAsState()
    // The Lasso swatch to ring: the bar recomposes only when the ring changes (the combine reruns on every Symbol change, its output is deduped).
    val ringed by remember(viewModel) {
        combine(viewModel.symbols, viewModel.editSelection.map { it?.ids }.distinctUntilChanged(), viewModel.symbolColour) { all, ids, colours ->
            ringedColour(all, ids, colours.palette)
        }.distinctUntilChanged()
    }.collectAsState(initial = null)
    val textSlot by remember(viewModel) { viewModel.text.slotState() }.collectAsState(initial = TextSlotState())
    val switches by viewModel.layers.switches.collectAsState()
    val messageViews = rememberLayerViews(viewModel, withHover = false)
    val scrolls = rememberPaletteScrolls(tools)
    val flipMovesTarget = remember { BooleanArray(1) }
    // A switch flip that moves the target changes toolState but must leave the Layers panel open; any other change closes it.
    LaunchedEffect(toolState) {
        if (flipMovesTarget[0]) flipMovesTarget[0] = false else panel.close()
    }
    LaunchedEffect(toolState.tool) { viewModel.dismissLink() }
    BarLayout(
        toolState,
        viewModel::tapTool,
        UndoControls(canUndo, canRedo, viewModel::undo, viewModel::redo),
        panel,
        saveFailed,
        onBarHeight = onBarHeight,
        linkBar = { LinkBar(viewModel.text.links) },
        layersHidden = switches?.hidden?.isNotEmpty() == true,
        seeThrough = {
            val named = Layer.entries.filter { messageViews?.get(it) == LayerView.SeeThrough }.toSet()
            if (panel.open == null && named.isNotEmpty()) {
                SeeThroughMessage(named) { named.forEach { viewModel.setLayerShown(it, true) } }
            }
        },
        panelContent = { open ->
            if (open == Panel.Layers) {
                val current = switches ?: LayerSwitches()
                LayersPanel(current) { layer, shown ->
                    flipMovesTarget[0] = switches != null && !shown &&
                        targetAfterHiding(toolState.tool, toolState.target, layer, current.hidden + layer) != toolState.target
                    viewModel.setLayerShown(layer, shown)
                }
                return@BarLayout
            }
            when (toolState.tool) {
                Tool.Symbol -> when (open) {
                    Panel.SymbolGroup -> SymbolGroupPanel(editTools, viewModel::setEditTools, panel)
                    Panel.SymbolScale -> SymbolScalePanel(viewModel.sheetScale, viewModel::setSheetScale, viewModel::saveSheetScale)
                    else -> SymbolColourPanel(open, panel, symbolColour, viewModel::pickSymbolColour, viewModel::saveSymbolColour)
                }
                Tool.Text -> when (open) {
                    Panel.AddColour, is Panel.EditColour -> ColourPanel(panel, open, "text", SYMBOL_COLOURS) {
                        viewModel.text.style.saveColour(open, it)
                    }
                    Panel.TextSize -> TextSizePanel(viewModel.text, remember(viewModel) { listOf(viewModel.pageSpaces, viewModel.sheetScale) })
                    Panel.Link -> LinkPanel(viewModel.text, panel)
                    else -> Unit
                }
                else -> InkPanel(open, panel, toolState.tool, tools, viewModel::setTools) { viewModel.setTools(it, save = false) }
            }
        },
    ) {
        when (val tool = toolState.tool) {
            Tool.Pen -> DrawPresets(tools.pen, tool, tools.palettes.pen, tools.sizes.pen, scrolls.pen, panel) {
                viewModel.setTools(tools.copy(pen = it))
            }
            Tool.Highlighter -> DrawPresets(
                tools.highlighter, tool, tools.palettes.highlighter, tools.sizes.highlighter, scrolls.highlighter, panel,
            ) { viewModel.setTools(tools.copy(highlighter = it)) }
            Tool.Symbol -> SymbolSlot(editTools, viewModel::setEditTools, panel, symbolColour.current)
            Tool.Cover -> CoverSlot(hasEditSelection, viewModel::deleteSelection)
            Tool.Text -> TextSlot(
                textSlot, viewModel.text.style, panel,
                onLink = {
                    viewModel.text.endTyping()
                    if (viewModel.text.selectedBox() != null) panel.toggle(Panel.Link)
                },
                onDelete = viewModel::deleteSelection,
            )
            Tool.Eraser -> {
                TargetControl(toolState.target, viewModel::setTarget)
                ToolbarDivider()
                EraserPresets(tools.eraser, tools.sizes.eraser, panel, enabled = toolState.target != Target.Symbols) {
                    viewModel.setTools(tools.copy(eraser = it))
                }
            }
            Tool.Lasso -> {
                TargetControl(toolState.target, viewModel::setTarget)
                ToolbarDivider()
                LassoActions(
                    lassoEnabled,
                    LassoControls(viewModel::deleteSelection, viewModel::copySelection, viewModel::paste, viewModel::recolourSymbols),
                    symbolColour.palette,
                    ringed,
                    scrolls.recolour,
                )
            }
        }
    }
}

internal val BAR_ELEVATION = 3.dp

@Composable
internal fun BarLayout(
    toolState: ToolState,
    onTool: (Tool) -> Unit,
    undo: UndoControls,
    panel: ToolPanelState,
    saveFailed: Boolean,
    panelContent: @Composable (Panel) -> Unit,
    onBarHeight: (Int) -> Unit = {},
    linkBar: @Composable () -> Unit = {},
    seeThrough: @Composable () -> Unit = {},
    layersHidden: Boolean = false,
    slot: @Composable () -> Unit,
) {
    Column(
        Modifier.padding(horizontal = SCREEN_GUTTER),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToolPanel(panel, panelContent)
        seeThrough()
        linkBar()
        if (saveFailed) Text("Last change not saved", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
        // Only the bar is measured (not the panel or warning above it), so the Page fits above the bar alone.
        Surface(
            modifier = Modifier.onSizeChanged { onBarHeight(it.height) }.onGloballyPositioned { panel.bar = it.boundsInRoot() }.semantics { contentDescription = "Toolbar" },
            shape = RoundedCornerShape(24.dp),
            tonalElevation = BAR_ELEVATION,
            shadowElevation = BAR_ELEVATION,
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = undo.onUndo, enabled = undo.canUndo, modifier = Modifier.size(40.dp)) {
                    Icon(UndoArrow, contentDescription = "Undo")
                }
                IconButton(onClick = undo.onRedo, enabled = undo.canRedo, modifier = Modifier.size(40.dp)) {
                    // Redo's arrow is Undo's, mirrored.
                    Icon(UndoArrow, contentDescription = "Redo", modifier = Modifier.graphicsLayer(scaleX = -1f))
                }
                ToolbarDivider()
                ToolRow(toolState, onTool)
                ToolbarDivider()
                SlotFrame(toolState.tool, slot)
                ToolbarDivider()
                Box {
                    Choice(
                        selected = panel.open == Panel.Layers,
                        label = "Layers",
                        onClick = { panel.toggle(Panel.Layers) },
                        modifier = Modifier.anchorsPanel(panel, Panel.Layers),
                    ) {
                        Icon(LayersIcon, contentDescription = null)
                    }
                    if (layersHidden) {
                        Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).size(8.dp).background(LAYERS_DOT, CircleShape))
                    }
                }
            }
        }
    }
}
