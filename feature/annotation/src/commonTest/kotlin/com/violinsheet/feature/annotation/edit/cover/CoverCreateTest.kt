package com.violinsheet.feature.annotation.edit.cover

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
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
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.CoverRow
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.edit.EditTool
import com.violinsheet.feature.annotation.edit.Mode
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CoverCreateTest {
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

    private val sheetId = 7L
    private val symbolDao = FakeSymbolDao()
    private var nextId = 100L
    private val pageSize = Size(200f, 300f)
    private val reach = 2f
    private val cream = 0xFFF3EBD8.toInt()
    private val grey = 0xFFE0E0E0.toInt()

    private var paper = cream
    private var sampleMillis = 0L
    private var sampleFails = false
    private val sampled = mutableListOf<Rect>()

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(FakeInkDao(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                    samplePaper = { _, _, rect ->
                        sampled += rect
                        delay(sampleMillis)
                        check(!sampleFails) { "render failed" }
                        paper
                    },
                ) { nextId++ }
            }
        }
        return ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
    }

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun TestScope.covering(): AnnotationViewModel {
        val vm = viewModel()
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.setMode(Mode.Edit)
        vm.tool(EditTool.Cover)
        return vm
    }

    private fun AnnotationViewModel.tool(tool: EditTool) = setEditTools(editTools.value.copy(chosen = tool))

    private fun AnnotationViewModel.tap(at: Offset) {
        edit.penDown(0, at, pageSize, reach, FrameHit.Outside)
        edit.penUp(at, moved = false, cancelled = false)
    }

    private fun AnnotationViewModel.drag(from: Offset, to: Offset, cancelled: Boolean = false) {
        edit.penDown(0, from, pageSize, reach, FrameHit.Outside)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = cancelled)
    }

    private fun AnnotationViewModel.selectedCover(): Long? = editSelection.value?.coverIds?.single()

    private fun Cover.rect() = Rect(left, top, right, bottom)

    private fun saved() = symbolDao.coverRows.map { Cover(it.id, it.pageIndex, it.left, it.top, it.right, it.bottom, it.colour) }

    @Test fun aDragDrawsOneCoverClampedToThePageSelectedInTheSampledColour() = runTest {
        val vm = covering()
        vm.drag(Offset(150f, 250f), Offset(260f, 340f))
        val shown = vm.covers.value.single()
        assertEquals(Rect(150f, 250f, 200f, 300f), shown.rect())
        assertEquals(shown.id, vm.selectedCover())
        assertTrue(vm.editSelection.value!!.ids.isEmpty(), "no Symbol selected")
        settle()
        val cover = vm.covers.value.single()
        assertEquals(cream, cover.colour)
        assertEquals(listOf(cover), saved())
        assertEquals(listOf(Rect(150f, 250f, 200f, 300f)), sampled)
        assertEquals(cover.id, vm.selectedCover())
        assertTrue(vm.canUndo.value)
    }

    @Test fun whileDraggingTheDraftFollowsThePenClampedAndGoesAtTheLift() = runTest {
        val vm = covering()
        vm.edit.penDown(0, Offset(20f, 30f), pageSize, reach, FrameHit.Outside)
        assertNull(vm.coverDrawing.value)
        vm.edit.dragTo(Offset(-10f, 60f))
        assertEquals(CoverDraft(0, Rect(0f, 30f, 20f, 60f)), vm.coverDrawing.value)
        vm.edit.penUp(Offset(-10f, 60f), moved = true, cancelled = false)
        assertNull(vm.coverDrawing.value)
        assertEquals(Rect(0f, 30f, 20f, 60f), vm.covers.value.single().rect())
    }

    @Test fun oneUndoRemovesTheCoverAndRedoBringsItBackSelected() = runTest {
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        settle()
        val cover = vm.covers.value.single()
        vm.undo()
        settle()
        assertTrue(vm.covers.value.isEmpty())
        assertTrue(saved().isEmpty())
        assertNull(vm.editSelection.value)
        assertFalse(vm.canUndo.value)
        vm.redo()
        settle()
        assertEquals(listOf(cover), vm.covers.value)
        assertEquals(listOf(cover), saved())
        assertEquals(cover.id, vm.selectedCover())
    }

    @Test fun aReloadKeepsTheCover() = runTest {
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        settle()
        val cover = vm.covers.value.single()
        val reopened = viewModel()
        settle()
        assertEquals(listOf(cover), reopened.covers.value)
    }

    @Test fun aTapDrawsNothingAndSelectsTheCoverUnderItOrClears() = runTest {
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        settle()
        val cover = vm.covers.value.single()
        vm.tap(Offset(120f, 120f))
        assertNull(vm.editSelection.value)
        vm.tap(Offset(30f, 30f))
        assertEquals(cover.id, vm.selectedCover())
        settle()
        assertEquals(listOf(cover), vm.covers.value)
        assertEquals(1, symbolDao.coverRows.size)
    }

    @Test fun aTapOnASymbolClearsAndNeverSelectsIt() = runTest {
        symbolDao.rows += SymbolRow(1, sheetId, 0, "fingering.1", 50f, 60f, 1f, 0xFF000000.toInt(), null, null, null)
        symbolDao.coverRows += CoverRow(2, sheetId, 0, 30f, 40f, 70f, 80f, cream)
        val vm = covering()
        vm.tap(Offset(35f, 75f))
        assertEquals(2L, vm.selectedCover())
        vm.tap(Offset(50f, 60f))
        assertNull(vm.editSelection.value)
        assertTrue(vm.covers.value.size == 1 && vm.symbols.value.size == 1)
    }

    @Test fun aTapAtTheTopmostOfTwoCoversSelectsIt() = runTest {
        symbolDao.coverRows += CoverRow(2, sheetId, 0, 30f, 40f, 70f, 80f, cream)
        symbolDao.coverRows += CoverRow(3, sheetId, 0, 50f, 60f, 90f, 100f, cream)
        val vm = covering()
        vm.tap(Offset(60f, 70f))
        assertEquals(3L, vm.selectedCover())
    }

    @Test fun sidesUnderTwoPointsGrowToTwo() = runTest {
        val vm = covering()
        vm.drag(Offset(10f, 10f), Offset(10.5f, 30f))
        assertEquals(Rect(9.25f, 10f, 11.25f, 30f), vm.covers.value.single().rect())
    }

    @Test fun aCancelledDragDrawsNothingAndKeepsTheSelection() = runTest {
        symbolDao.coverRows += CoverRow(2, sheetId, 0, 30f, 40f, 70f, 80f, cream)
        val vm = covering()
        vm.tap(Offset(35f, 75f))
        vm.drag(Offset(100f, 100f), Offset(150f, 150f), cancelled = true)
        settle()
        assertEquals(listOf(2L), vm.covers.value.map { it.id })
        assertNull(vm.coverDrawing.value)
        assertEquals(2L, vm.selectedCover())
        assertFalse(vm.canUndo.value)
    }

    @Test fun undoWaitsWhileSampling() = runTest {
        sampleMillis = 500
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        runCurrent()
        assertFalse(vm.canUndo.value)
        vm.undo()
        assertEquals(1, vm.covers.value.size, "undo waited")
        advanceTimeBy(501)
        runCurrent()
        assertTrue(vm.canUndo.value)
        vm.undo()
        assertTrue(vm.covers.value.isEmpty())
    }

    @Test fun aSamplingOverOneSecondGivesWhite() = runTest {
        sampleMillis = 5_000
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        advanceTimeBy(999)
        runCurrent()
        assertFalse(vm.canUndo.value)
        advanceTimeBy(2)
        runCurrent()
        assertTrue(vm.canUndo.value)
        assertEquals(PAPER_WHITE, vm.covers.value.single().colour)
        assertEquals(PAPER_WHITE, saved().single().colour)
    }

    @Test fun aFailedSamplingGivesWhite() = runTest {
        sampleFails = true
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        settle()
        assertEquals(PAPER_WHITE, vm.covers.value.single().colour)
        assertTrue(vm.canUndo.value)
    }

    @Test fun aNewCoverShowsInTheLastSampledColourUntilItsOwnArrives() = runTest {
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        assertEquals(PAPER_WHITE, vm.covers.value.single().colour, "white before any sample")
        settle()
        paper = grey
        vm.drag(Offset(100f, 100f), Offset(140f, 120f))
        assertEquals(cream, vm.covers.value.last().colour)
        settle()
        assertEquals(grey, vm.covers.value.last().colour)
        sampleFails = true
        vm.drag(Offset(100f, 200f), Offset(140f, 220f))
        assertEquals(grey, vm.covers.value.last().colour)
        settle()
        assertEquals(PAPER_WHITE, vm.covers.value.last().colour)
        vm.drag(Offset(10f, 200f), Offset(40f, 220f))
        assertEquals(grey, vm.covers.value.last().colour, "a failed sample leaves the last sampled colour")
    }

    @Test fun aToolSwitchMidDragDropsTheDrawing() = runTest {
        val vm = covering()
        vm.edit.penDown(0, Offset(20f, 20f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(60f, 40f))
        vm.tool(EditTool.Lasso)
        assertNull(vm.coverDrawing.value)
        vm.edit.penUp(Offset(60f, 40f), moved = true, cancelled = false)
        settle()
        assertTrue(vm.covers.value.isEmpty())
        assertFalse(vm.canUndo.value)
    }

    @Test fun aFingerTapMidDragLeavesTheDrawingGoing() = runTest {
        val vm = covering()
        vm.edit.penDown(0, Offset(20f, 20f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(60f, 40f))
        vm.onFingerTap()
        vm.edit.penUp(Offset(60f, 40f), moved = true, cancelled = false)
        settle()
        assertEquals(1, vm.covers.value.size)
    }

    @Test fun theSelectionTheUserLeftDuringSamplingStays() = runTest {
        sampleMillis = 500
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(60f, 40f))
        vm.tap(Offset(150f, 150f))
        assertNull(vm.editSelection.value)
        settle()
        assertTrue(vm.canUndo.value)
        assertNull(vm.editSelection.value)
    }

    @Test fun afterReopeningANewCoverShowsInTheNewestSavedCoversColour() = runTest {
        symbolDao.coverRows += CoverRow(1, sheetId, 0, 30f, 40f, 70f, 80f, cream)
        symbolDao.coverRows += CoverRow(2, sheetId, 0, 30f, 140f, 70f, 180f, grey)
        val vm = covering()
        vm.drag(Offset(100f, 100f), Offset(140f, 120f))
        assertEquals(grey, vm.covers.value.last().colour)
    }
}
