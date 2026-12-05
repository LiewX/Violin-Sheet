package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.layer.LayerSwitchStore
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.InkPoint
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.StrokeTool
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.feature.annotation.text.LinkPrompt
import com.violinsheet.feature.annotation.text.TextGrip
import com.violinsheet.feature.annotation.text.TextPress
import com.violinsheet.feature.annotation.text.TextSheet
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LayerVisibilityTest {
    private class FakeStore(var mask: Int = 0) : LayerSwitchStore {
        val saved = mutableListOf<Int>()
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun hiddenLayers(sheetId: Long): Int {
            gate?.await()
            return mask
        }

        override fun saveHiddenLayers(sheetId: Long, mask: Int): Deferred<Unit> {
            saved += mask
            return CompletableDeferred(Unit)
        }
    }

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private val pageSize = Size(200f, 300f)
    private val shown = Rect(100f, 200f, 300f, 240f)
    private val page = PagePlacement(0, pageSize, scale = 1f, offset = Offset.Zero)
    private val linkUrl = "https://imslp.org"

    private fun TestScope.open(mask: Int = 0, store: FakeStore = FakeStore(mask)): Pair<AnnotationViewModel, TextSheet> {
        val sheet = TextSheet(this)
        val callerGate = store.gate
        val gate = callerGate ?: CompletableDeferred<Unit>().also { store.gate = it }
        val vm = sheet.open(store)
        vm.pickTool(Tool.Pen)
        if (callerGate == null) gate.complete(Unit)
        sheet.settle()
        return vm to sheet
    }

    private fun AnnotationViewModel.view(layer: Layer): LayerView = layerView(
        layer, layers.switches.value!!, layers.pending.value,
        toolState.value.usedLayers(erasingAll.value || layers.hover.value),
        selectedLayers(selection.value, editSelection.value, text.lasso.ids.value, text.selection.value, text.typing.value?.draft?.id),
    )

    private fun AnnotationViewModel.pick(tool: Tool, target: Target? = null) {
        pickTool(tool)
        if (target != null) setTarget(target)
    }

    private fun TestScope.placeSymbol(vm: AnnotationViewModel, sheet: TextSheet) {
        vm.pickTool(Tool.Symbol)
        vm.edit.penDown(0, Offset(50f, 60f), pageSize, 2f, FrameHit.Outside)
        vm.edit.penUp(Offset(50f, 60f), moved = false, cancelled = false)
        sheet.settle()
        assertNotNull(vm.editSelection.value)
    }

    @Test fun aSheetOpenedWithALayerOffStartsOutOfView() = runTest {
        val (vm, _) = open(mask = 3)
        assertEquals(setOf(Layer.Ink, Layer.Edit), vm.layers.switches.value?.hidden)
        assertEquals(setOf(Layer.Ink, Layer.Edit), vm.layers.pending.value)
        assertEquals(LayerView.OutOfView, vm.view(Layer.Ink))
        assertEquals(LayerView.OutOfView, vm.view(Layer.Edit))
        assertEquals(LayerView.Shown, vm.view(Layer.Text))
    }

    @Test fun withNoStoreEverythingIsShown() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        assertEquals(emptySet(), vm.layers.switches.value?.hidden)
    }

    @Test fun pickingAToolThatUsesTheLayerWakesIt() = runTest {
        val (vm, _) = open(mask = 1)
        vm.pickTool(Tool.Eraser)
        assertEquals(emptySet(), vm.layers.pending.value)
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Ink))
    }

    @Test fun pickingAToolThatDoesNotUseTheLayerLeavesItOut() = runTest {
        val (vm, _) = open(mask = 1)
        vm.pickTool(Tool.Symbol)
        assertEquals(setOf(Layer.Ink), vm.layers.pending.value)
        assertEquals(LayerView.OutOfView, vm.view(Layer.Ink))
    }

    @Test fun cyclingTheTargetWakesOnlyATargetThatIncludesTheLayer() = runTest {
        val (vm, _) = open(mask = 2)
        vm.pickTool(Tool.Eraser)
        assertEquals(setOf(Layer.Edit), vm.layers.pending.value)
        vm.tapTool(Tool.Eraser)
        assertEquals(Target.Symbols, vm.toolState.value.target)
        assertEquals(emptySet(), vm.layers.pending.value)
    }

    @Test fun aPenDownWakesTheToolsLayersOnly() = runTest {
        val (vm, _) = open(mask = 3)
        vm.onPenDown(0)
        assertEquals(setOf(Layer.Edit), vm.layers.pending.value)
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Ink))
        assertEquals(LayerView.OutOfView, vm.view(Layer.Edit))
    }

    @Test fun aSideButtonEraseOnAllShowsEditSeeThroughWhileItRunsAndOutAfter() = runTest {
        val (vm, sheet) = open()
        vm.pick(Tool.Eraser, Target.All)
        vm.pickTool(Tool.Pen)
        vm.setLayerShown(Layer.Ink, false)
        vm.setLayerShown(Layer.Edit, false)
        assertEquals(Target.All, vm.toolState.value.target)
        assertEquals(LayerView.OutOfView, vm.view(Layer.Edit))
        vm.beginErase(vm.tools.value.eraser)
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Edit))
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Ink))
        vm.endErase(cancelled = false)
        sheet.settle()
        assertEquals(LayerView.OutOfView, vm.view(Layer.Edit))
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Ink))
    }

    @Test fun anUndoneSymbolOnAHiddenLayerIsSeeThroughUntilDeselected() = runTest {
        val (vm, sheet) = open()
        placeSymbol(vm, sheet)
        vm.deleteSelection()
        sheet.settle()
        vm.setLayerShown(Layer.Edit, false)
        vm.pick(Tool.Lasso, Target.Ink)
        vm.undo()
        sheet.settle()
        assertNotNull(vm.editSelection.value)
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Edit))
        vm.clearSelection()
        assertEquals(LayerView.OutOfView, vm.view(Layer.Edit))
    }

    @Test fun pastedSymbolsOnAHiddenLayerAreSeeThrough() = runTest {
        val (vm, sheet) = open()
        placeSymbol(vm, sheet)
        vm.copySelection()
        vm.setLayerShown(Layer.Edit, false)
        vm.pick(Tool.Lasso, Target.Ink)
        vm.onPenDown(0)
        vm.paste()
        sheet.settle()
        assertNotNull(vm.editSelection.value)
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Edit))
    }

    @Test fun switchingOffALayerClearsASelectionOnIt() = runTest {
        val (vm, sheet) = open()
        placeSymbol(vm, sheet)
        vm.setLayerShown(Layer.Edit, false)
        assertNull(vm.editSelection.value)
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun switchingOffTextEndsTypingAndClearsTheBox() = runTest {
        val (vm, sheet) = open()
        vm.text.startTyping(sheet.boxA)
        vm.setLayerShown(Layer.Text, false)
        assertNull(vm.text.typing.value)
        assertNull(vm.text.selection.value)
    }

    @Test fun aSelectionOnAnotherLayerStaysWhenTheTargetDoesNotMove() = runTest {
        val (vm, sheet) = open()
        placeSymbol(vm, sheet)
        vm.setLayerShown(Layer.Ink, false)
        assertNotNull(vm.editSelection.value)
        assertEquals(Target.Symbols, vm.toolState.value.target)
    }

    @Test fun anEraserOnInkMovesToSymbolsWhenInkGoesOff() = runTest {
        val (vm, _) = open()
        vm.pick(Tool.Eraser, Target.Ink)
        vm.setLayerShown(Layer.Ink, false)
        assertEquals(Target.Symbols, vm.toolState.value.target)
        assertEquals(setOf(Layer.Ink), vm.layers.pending.value)
    }

    @Test fun aLassoOnInkClearsItsSelectionAndMovesWhenInkGoesOff() = runTest {
        val (vm, sheet) = open()
        vm.addStrokes(listOf(InkStroke(2000, 0, 0xFF000000.toInt(), 1f, List(101) { InkPoint(it.toFloat(), 50f, 0.5f, it.toLong()) }, StrokeTool.Pen)))
        vm.pick(Tool.Lasso, Target.Ink)
        sheet.settle()
        vm.select(0, listOf(2000L))
        assertNotNull(vm.selection.value)
        vm.setLayerShown(Layer.Ink, false)
        assertNull(vm.selection.value)
        assertEquals(Target.Symbols, vm.toolState.value.target)
    }

    @Test fun aPenOnAllMovesToInkWhenEditGoesOff() = runTest {
        val (vm, _) = open()
        vm.pick(Tool.Eraser, Target.All)
        vm.pickTool(Tool.Pen)
        vm.setLayerShown(Layer.Edit, false)
        assertEquals(Target.Ink, vm.toolState.value.target)
    }

    @Test fun aPenOnInkStaysPendingWhenInkGoesOffUntilTheSideButtonHovers() = runTest {
        val (vm, _) = open()
        vm.setLayerShown(Layer.Ink, false)
        assertEquals(Target.Ink, vm.toolState.value.target)
        assertEquals(LayerView.OutOfView, vm.view(Layer.Ink))
        vm.eraseHovered(true)
        assertEquals(emptySet(), vm.layers.pending.value)
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Ink))
    }

    @Test fun aHoverWithTheTextToolWakesNothing() = runTest {
        val (vm, _) = open()
        vm.setLayerShown(Layer.Edit, false)
        vm.pickTool(Tool.Text)
        vm.eraseHovered(true)
        assertEquals(setOf(Layer.Edit), vm.layers.pending.value)
    }

    @Test fun theTextToolKeepsItsBoxWhenTheTargetMoves() = runTest {
        val (vm, sheet) = open()
        vm.pick(Tool.Text)
        vm.text.penTap(0, Offset(50f, 50f), sheet.boxA.id)
        vm.setLayerShown(Layer.Ink, false)
        assertEquals(Target.Symbols, vm.toolState.value.target)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
    }

    @Test fun aLassoOnAllStaysAllWhenOnlyTextGoesOff() = runTest {
        val (vm, _) = open()
        vm.pick(Tool.Lasso, Target.All)
        vm.setLayerShown(Layer.Text, false)
        assertEquals(Target.All, vm.toolState.value.target)
    }

    @Test fun switchingALayerBackOnLeavesTheTarget() = runTest {
        val (vm, _) = open()
        vm.pick(Tool.Eraser, Target.Ink)
        vm.setLayerShown(Layer.Ink, false)
        vm.setLayerShown(Layer.Ink, true)
        assertEquals(Target.Symbols, vm.toolState.value.target)
        assertEquals(emptySet(), vm.layers.pending.value)
        assertEquals(LayerView.Shown, vm.view(Layer.Ink))
    }

    @Test fun theMaskIsSavedOnEveryChange() = runTest {
        val store = FakeStore(4)
        val (vm, _) = open(store = store)
        vm.setLayerShown(Layer.Ink, false)
        vm.setLayerShown(Layer.Text, true)
        vm.setLayerShown(Layer.Ink, false)
        assertEquals(listOf(5, 1), store.saved)
        assertEquals(1, vm.layers.switches.value?.mask)
    }

    @Test fun openingNeverWritesTheMask() = runTest {
        val store = FakeStore(4)
        open(store = store)
        assertEquals(emptyList(), store.saved)
    }

    @Test fun aSwitchBeforeTheLoadIsIgnored() = runTest {
        val store = FakeStore(4).apply { gate = CompletableDeferred() }
        val (vm, sheet) = open(store = store)
        vm.setLayerShown(Layer.Ink, false)
        assertEquals(emptyList(), store.saved)
        store.gate?.complete(Unit)
        sheet.settle()
        assertEquals(4, vm.layers.switches.value?.mask)
    }

    private fun TestScope.linkSheet(mask: Int, store: FakeStore = FakeStore(mask)): Triple<AnnotationViewModel, TextSheet, Long> {
        val sheet = TextSheet(this)
        val linked = sheet.boxA.copy(id = 2L, text = "imslp", link = linkUrl)
        sheet.dao.textBoxRows += sheet.row(linked)
        val vm = sheet.open(store)
        sheet.settle()
        vm.text.links.press = { at -> linked.takeIf { shown.inflate(8f).contains(at) } }
        return Triple(vm, sheet, linked.id)
    }

    private val onLink = Offset(150f, 220f)

    @Test fun anOutOfViewLinkDoesNotOpenWithThePen() = runTest {
        val (vm, sheet, _) = linkSheet(mask = 4)
        vm.pickTool(Tool.Pen)
        assertNull(vm.linkAt(onLink))
        vm.onFingerTap(atEdge = false, position = onLink)
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun aShownLinkOpens() = runTest {
        val (vm, sheet, id) = linkSheet(mask = 0)
        vm.pickTool(Tool.Pen)
        assertTrue(vm.onFingerTap(atEdge = false, position = onLink))
        sheet.settle()
        assertEquals(LinkPrompt(id, linkUrl, true), vm.text.links.prompt.value)
    }

    @Test fun aSeeThroughLinkOpensWithALassoOnAll() = runTest {
        val (vm, sheet, id) = linkSheet(mask = 4)
        vm.pick(Tool.Lasso, Target.All)
        vm.onPenDown(0)
        assertTrue(vm.onFingerTap(atEdge = false, position = onLink))
        sheet.settle()
        assertEquals(LinkPrompt(id, linkUrl, true), vm.text.links.prompt.value)
    }

    @Test fun noLinkOpensBeforeTheMaskLoads() = runTest {
        val store = FakeStore(0).apply { gate = CompletableDeferred() }
        val (vm, sheet, id) = linkSheet(mask = 0, store = store)
        assertNull(vm.linkAt(onLink))
        store.gate?.complete(Unit)
        sheet.settle()
        assertEquals(id, vm.linkAt(onLink)?.id)
    }

    @Test fun aTextToolFingerTapSelectsTheBoxAndWakesText() = runTest {
        val (vm, sheet, _) = linkSheet(mask = 0)
        vm.pickTool(Tool.Text)
        vm.setLayerShown(Layer.Text, false)
        assertEquals(setOf(Layer.Text), vm.layers.pending.value)
        vm.text.fingerPress = { at -> TextPress(page, at, sheet.boxA.id, TextGrip.Move, shown) }
        vm.onFingerTap(atEdge = false, position = onLink)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        assertEquals(emptySet(), vm.layers.pending.value)
        assertEquals(LayerView.SeeThrough, vm.view(Layer.Text))
    }
}
