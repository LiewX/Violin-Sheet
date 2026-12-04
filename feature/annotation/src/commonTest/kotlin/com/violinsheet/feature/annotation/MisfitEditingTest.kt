package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.violinsheet.core.data.ink.InkDao
import com.violinsheet.core.data.ink.InkRepository
import com.violinsheet.core.data.ink.InkStrokeRow
import com.violinsheet.core.data.settings.SettingDao
import com.violinsheet.core.data.settings.SettingValue
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.symbol.CoverRow
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.ink.DragKind
import com.violinsheet.core.ink.FRAME_MIN_SIDE
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.InkPoint
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.Selection
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.StrokeTool
import com.violinsheet.feature.annotation.edit.EDIT_FRAME_GAP
import com.violinsheet.feature.annotation.edit.EditSelection
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.noScales
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MisfitEditingTest {
    private class FakeInkDao : InkDao {
        override suspend fun forSheet(sheetId: Long) = emptyList<InkStrokeRow>()
        override suspend fun insert(rows: List<InkStrokeRow>) = Unit
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) = emptyList<Long>()
    }

    private class FakeSettings : SettingDao {
        override fun observe(key: String) = flowOf<String?>(null)
        override suspend fun upsert(value: SettingValue) = Unit
        override suspend fun delete(key: String) = Unit
    }

    private val symbolDao = FakeSymbolDao()
    private var nextId = 5000L
    private var sampleMillis = 0L
    private val pageSize = Size(200f, 300f)
    private val cream = 0xFFF3EBD8.toInt()
    private val onLine = Offset(50f, 50f)
    private val onSymbol = Offset(150f, 200f)
    private val onCover = Offset(40f, 200f)
    private val by = Offset(10f, 20f)
    private val aroundSymbol = box(130f, 180f, 170f, 220f)
    private val aroundCover = box(10f, 170f, 70f, 230f)
    private val aroundBoth = box(10f, 170f, 170f, 230f)
    private val aroundLine = box(-10f, 40f, 110f, 60f)
    private val aroundLines = box(-10f, 40f, 110f, 110f)

    private fun box(l: Float, t: Float, r: Float, b: Float) = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_500)
        runCurrent()
    }

    private fun line(id: Long, y: Float) =
        InkStroke(id, 0, 0xFF000000.toInt(), 1f, List(101) { InkPoint(it.toFloat(), y, 0.5f, it.toLong()) }, StrokeTool.Pen)

    private fun symbol(id: Long, at: Offset) =
        SymbolRow(id, 7, 0, "fingering.1", at.x, at.y, 1f, 0xFF000000.toInt(), null, null, null)

    private fun TestScope.viewModel(vararg more: SymbolRow): AnnotationViewModel {
        symbolDao.coverRows += CoverRow(1, 7, 0, 20f, 180f, 60f, 220f, cream)
        symbolDao.rows += symbol(3, onSymbol)
        symbolDao.rows += more
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    7, InkRepository(FakeInkDao(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                    samplePaper = { _, _, _ ->
                        delay(sampleMillis)
                        cream
                    },
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.addStrokes(listOf(line(1000, 50f)))
        vm.addStrokes(listOf(line(2000, 100f)))
        return vm
    }

    private fun AnnotationViewModel.lassoOn(target: Target) {
        pickTool(if (target == Target.Ink) Tool.Pen else Tool.Symbol)
        pickTool(Tool.Lasso)
    }

    private fun TestScope.inkMisfit(loop: List<Offset> = aroundLine, vararg more: SymbolRow): AnnotationViewModel {
        val vm = viewModel(*more)
        vm.lassoOn(Target.Ink)
        vm.lassoDone(0, loop)
        vm.beginDrag(DragKind.Move, onLine, pageSize)
        vm.dragTo(onLine + by)
        vm.endDrag(cancelled = false)
        vm.lassoOn(Target.Symbols)
        vm.undo()
        assertEquals(Misfit.Ink, vm.misfit.current)
        return vm
    }

    private fun TestScope.editMisfit(loop: List<Offset> = aroundSymbol, at: Offset = onSymbol, vararg more: SymbolRow): AnnotationViewModel {
        val vm = viewModel(*more)
        vm.lassoOn(Target.Symbols)
        vm.edit.loopDone(0, loop)
        vm.edit.penDown(0, at, pageSize, 2f, FrameHit.Inside)
        vm.edit.dragTo(at - by)
        vm.edit.penUp(at - by, moved = true, cancelled = false)
        settle()
        vm.lassoOn(Target.Ink)
        vm.undo()
        assertEquals(Misfit.Edit, vm.misfit.current)
        return vm
    }

    private fun AnnotationViewModel.drag(from: Offset, by: Offset, cancelled: Boolean = false): Boolean {
        misfit.penDown(0, from, pageSize)
        misfit.dragTo(from + by)
        return misfit.penUp(from + by, moved = true, cancelled = cancelled)
    }

    private fun AnnotationViewModel.tap(at: Offset) {
        misfit.penDown(0, at, pageSize)
        if (misfit.penUp(at, moved = false, cancelled = false)) misfit.tapAt(0, at, 4f, 8f)
    }

    private fun AnnotationViewModel.start(id: Long) = strokes.value.single { it.id == id }.points.first().let { Offset(it.x, it.y) }

    private fun AnnotationViewModel.symbolAt(id: Long = 3) = symbols.value.single { it.id == id }.let { Offset(it.x, it.y) }

    private fun AnnotationViewModel.coverAt() = covers.value.single().let { Offset(it.left, it.top) }

    private fun AnnotationViewModel.assertOneSelection() =
        assertFalse(selection.value != null && editSelection.value != null, "two selections")

    @Test fun onlyTheLassoHasAMisfitAndOnlyForKindsOutsideItsTarget() {
        val frame = SelectionFrame(Offset(50f, 50f), Size(10f, 10f), 0f)
        val ink = Selection(0, listOf(1), frame, null)
        val symbol = EditSelection(0, setOf(1), frame, null)
        val cover = EditSelection(0, emptySet(), frame, null, coverIds = setOf(2))
        val both = EditSelection(0, setOf(1), frame, null, coverIds = setOf(2))
        val text = setOf(9L)
        val fitting = mapOf(Target.Ink to "ink", Target.Symbols to "edit", Target.All to "ink edit")
        for (tool in Tool.entries) for (target in Target.entries) {
            val state = ToolState(tool, target)
            fun misfit(kinds: Set<Selected>, fits: Boolean) = if (tool != Tool.Lasso || fits) null else Misfit(kinds)
            val fits = fitting.getValue(target).split(" ")
            assertNull(misfitOf(state, null, null), "$state")
            assertEquals(misfit(setOf(Selected.Ink), "ink" in fits), misfitOf(state, ink, null), "ink, $state")
            for (edit in listOf(symbol, cover, both)) {
                assertEquals(misfit(setOf(Selected.Edit), "edit" in fits), misfitOf(state, null, edit), "edit, $state")
            }
            assertEquals(misfit(setOf(Selected.Text), false), misfitOf(state, null, null, text), "text, $state")
            assertEquals(misfit(setOf(Selected.Ink, Selected.Edit), false), misfitOf(state, ink, symbol), "ink and edit, $state")
        }
    }

    @Test fun anInkMisfitMovesInOneStepAndStaysSelected() = runTest {
        val vm = inkMisfit()
        assertFalse(vm.drag(onLine, by))
        assertEquals(Offset(10f, 70f), vm.start(1000))
        assertEquals(listOf(1000L), vm.selection.value?.ids)
        vm.undo()
        assertEquals(Offset(0f, 50f), vm.start(1000))
        assertEquals(Misfit.Ink, vm.misfit.current)
        vm.redo()
        assertEquals(Offset(10f, 70f), vm.start(1000))
        assertEquals(Misfit.Ink, vm.misfit.current)
    }

    @Test fun anInkMisfitStopsAtThePageEdge() = runTest {
        val vm = inkMisfit()
        vm.drag(onLine, Offset(0f, 900f))
        assertTrue(vm.start(1000).y in 290f..300f)
    }

    @Test fun anEditMisfitMovesInOneStepAndStaysSelected() = runTest {
        for ((loop, at) in listOf(aroundSymbol to onSymbol, aroundCover to onCover, aroundBoth to onCover)) {
            symbolDao.rows.clear()
            symbolDao.coverRows.clear()
            val vm = editMisfit(loop, at)
            val picked = vm.editSelection.value!!.let { it.ids to it.coverIds }
            val movesSymbol = 3L in picked.first
            val movesCover = 1L in picked.second
            assertFalse(vm.drag(at, by))
            settle()
            assertEquals(if (movesSymbol) onSymbol + by else onSymbol, vm.symbolAt())
            assertEquals(Offset(20f, 180f) + if (movesCover) by else Offset.Zero, vm.coverAt())
            assertEquals(picked, vm.editSelection.value?.let { it.ids to it.coverIds })
            vm.undo()
            assertEquals(onSymbol, vm.symbolAt())
            assertEquals(Offset(20f, 180f), vm.coverAt())
            assertEquals(Misfit.Edit, vm.misfit.current)
        }
    }

    @Test fun aCancelledDragPutsAMisfitBackAndALostLiftKeepsWhatWasDone() = runTest {
        val ink = inkMisfit()
        assertFalse(ink.drag(onLine, by, cancelled = true))
        assertEquals(Offset(0f, 50f), ink.start(1000))
        assertNull(ink.selection.value?.preview)
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit()
        assertFalse(edit.drag(onSymbol, by, cancelled = true))
        assertEquals(onSymbol, edit.symbolAt())
        assertNull(edit.editSelection.value?.preview)
        edit.drag(onSymbol, by)
        assertEquals(onSymbol + by, edit.symbolAt())
    }

    @Test fun aStillTapOnNothingKeepsTheMisfit() = runTest {
        val ink = inkMisfit()
        ink.tap(onLine)
        assertEquals(listOf(1000L), ink.selection.value?.ids)
        assertNull(ink.editSelection.value)
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit()
        edit.tap(onSymbol)
        assertEquals(setOf(3L), edit.editSelection.value?.ids)
        assertNull(edit.selection.value)
    }

    @Test fun aStillTapOnTheTargetsItemPicksItInsteadOfTheMisfit() = runTest {
        val ink = inkMisfit(aroundLine, symbol(4, onLine))
        ink.tap(onLine)
        assertNull(ink.selection.value)
        assertEquals(setOf(4L), ink.editSelection.value?.ids)
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit()
        edit.addStrokes(listOf(line(3000, 200f).let { s -> s.copy(points = s.points.map { it.copy(x = it.x + 90f) }) }))
        edit.tap(onSymbol)
        assertNull(edit.editSelection.value)
        assertEquals(listOf(3000L), edit.selection.value?.ids)
    }

    @Test fun aStillTapInsideAMultipleMisfitChangesNothing() = runTest {
        val ink = inkMisfit(aroundLines, symbol(4, onLine))
        ink.tap(onLine)
        assertEquals(listOf(1000L, 2000L), ink.selection.value?.ids)
        assertNull(ink.editSelection.value)
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit(aroundBoth, onCover)
        edit.addStrokes(listOf(line(3000, 200f)))
        edit.tap(onCover)
        assertEquals(setOf(3L) to setOf(1L), edit.editSelection.value?.let { it.ids to it.coverIds })
        assertNull(edit.selection.value)
    }

    @Test fun clearingAMisfitKeepsTheTapCycle() = runTest {
        val vm = inkMisfit(aroundLine, symbol(4, onSymbol), symbol(5, onSymbol))
        fun tapOnSymbols() = vm.edit.loopTapped(0, onSymbol, 8f)
        tapOnSymbols()
        assertEquals(setOf(5L), vm.editSelection.value?.ids)
        vm.edit.clearSelection()
        vm.select(0, listOf(1000))
        tapOnSymbols()
        assertEquals(setOf(5L), vm.editSelection.value?.ids)
        vm.select(0, listOf(1000))
        vm.misfit.clear()
        assertNull(vm.selection.value)
        tapOnSymbols()
        assertEquals(setOf(4L), vm.editSelection.value?.ids)
    }

    @Test fun selectingATargetsItemAfterAMisfitLeavesOneSelectionAndOneDeleteStep() = runTest {
        val vm = inkMisfit()
        vm.misfit.clear()
        vm.edit.penDown(0, onSymbol, pageSize, 2f, FrameHit.Outside)
        vm.edit.penUp(onSymbol, moved = false, cancelled = false)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        assertNull(vm.selection.value)
        vm.deleteSelection()
        assertEquals(2, vm.strokes.value.size)
        vm.undo()
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun aLoopThatEndsAfterAnUndoSelectedAMisfitLeavesOneSelection() = runTest {
        val ink = inkMisfit()
        ink.edit.loopDone(0, aroundSymbol)
        ink.assertOneSelection()
        assertEquals(setOf(3L), ink.editSelection.value?.ids)
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit()
        edit.lassoDone(0, aroundLine)
        edit.assertOneSelection()
        assertEquals(listOf(1000L), edit.selection.value?.ids)
    }

    @Test fun aPasteWithTargetSymbolsIsAMisfitThatMoves() = runTest {
        val vm = viewModel()
        vm.lassoOn(Target.Ink)
        vm.lassoDone(0, aroundLine)
        vm.copySelection()
        vm.lassoOn(Target.Symbols)
        vm.paste()
        assertEquals(Misfit.Ink, vm.misfit.current)
        val id = vm.selection.value!!.ids.single()
        val before = vm.start(id)
        vm.drag(before, by)
        assertEquals(before + by, vm.start(id))
        vm.undo()
        assertEquals(before, vm.start(id))
    }

    @Test fun deletingAMisfitIsOneStep() = runTest {
        val ink = inkMisfit()
        ink.deleteSelection()
        assertEquals(listOf(2000L), ink.strokes.value.map { it.id })
        ink.undo()
        assertEquals(2, ink.strokes.value.size)
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit(aroundBoth, onCover)
        edit.deleteSelection()
        assertTrue(edit.symbols.value.isEmpty() && edit.covers.value.isEmpty())
        edit.undo()
        assertTrue(edit.symbols.value.size == 1 && edit.covers.value.size == 1)
    }

    @Test fun aToolChangeMidDragEndsItWithNoStepAndNoTap() = runTest {
        val vm = inkMisfit()
        vm.misfit.penDown(0, onLine, pageSize)
        vm.misfit.dragTo(onLine + by)
        vm.pickTool(Tool.Symbol)
        vm.misfit.dragTo(onLine + by * 2f)
        assertFalse(vm.misfit.penUp(onLine, moved = false, cancelled = false))
        assertEquals(Offset(0f, 50f), vm.start(1000))
        assertNull(vm.selection.value)
    }

    @Test fun aCoverMisfitWaitsForTheRunningPaperSample() = runTest {
        val vm = editMisfit(aroundCover, onCover)
        sampleMillis = 500
        vm.drag(onCover, by)
        runCurrent()
        vm.misfit.penDown(0, onCover + by, pageSize)
        vm.misfit.dragTo(onCover)
        assertFalse(vm.misfit.penUp(onCover, moved = false, cancelled = false))
        settle()
        assertEquals(Offset(20f, 180f) + by, vm.coverAt())
    }

    @Test fun aMisfitIsNeitherCopiedNorRecoloured() = runTest {
        val ink = inkMisfit()
        ink.copySelection()
        assertFalse(ink.canPaste.value)
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit()
        val before = edit.symbols.value
        val picked = edit.symbolColour.value
        val other = picked.palette.first { it != before.single().colour }
        edit.recolourSymbols(other)
        edit.pickSymbolColour(other)
        assertEquals(before, edit.symbols.value)
        assertEquals(picked, edit.symbolColour.value)
        assertEquals(Misfit.Edit, edit.misfit.current)
    }

    @Test fun thePenHitsAMisfitOnItsFrameOnly() = runTest {
        val placements = listOf(PagePlacement(0, pageSize, 1f, Offset.Zero))
        val density = Density(1f)
        val ink = inkMisfit()
        assertNotNull(ink.misfit.pageHit(onLine, placements, density))
        val frame = ink.selection.value!!.frame
        val right = frame.center.x + frame.halfSize.width
        assertNotNull(ink.misfit.pageHit(Offset(right + 7f, 50f), placements, density), "inside margin")
        assertNull(ink.misfit.pageHit(Offset(right + 9f, 50f), placements, density), "corner reach")
        assertNull(ink.misfit.pageHit(Offset(50f, 6f), placements, density), "rotate handle")
        assertNull(ink.misfit.pageHit(Offset(50f, 150f), placements, density))
        assertNull(ink.misfit.pageHit(onLine, emptyList(), density))
        ink.misfit.clear()
        assertNull(ink.misfit.pageHit(onLine, placements, density))
        symbolDao.rows.clear()
        symbolDao.coverRows.clear()
        val edit = editMisfit()
        assertNotNull(edit.misfit.pageHit(onSymbol, placements, density))
        val shown = edit.editSelection.value!!.frame.shownAt(placements.single(), FRAME_MIN_SIDE.value, EDIT_FRAME_GAP.value)
        val corner = shown.center + Offset(shown.halfSize.width, shown.halfSize.height)
        assertNotNull(edit.misfit.pageHit(corner + Offset(7f, 7f), placements, density), "inside margin")
        assertNull(edit.misfit.pageHit(corner + Offset(9f, 9f), placements, density), "corner reach")
        assertNull(edit.misfit.pageHit(Offset(50f, 100f), placements, density))
    }
}
