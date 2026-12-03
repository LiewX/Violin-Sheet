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
class CoverSelectTest {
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
    private val black = 0xFF000000.toInt()

    private var paper = cream
    private var sampleMillis = 0L
    private var sampleFails = false
    private val sampled = mutableListOf<Rect>()

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.viewModel(store: ViewModelStore): AnnotationViewModel {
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
        return ViewModelProvider.create(store, factory)[AnnotationViewModel::class]
    }

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun TestScope.covered(store: ViewModelStore = ViewModelStore()): AnnotationViewModel {
        val vm = viewModel(store)
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.setMode(Mode.Edit)
        vm.tool(EditTool.Cover)
        vm.edit.penDown(0, Offset(40f, 40f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(60f, 70f))
        vm.edit.penUp(Offset(60f, 70f), moved = true, cancelled = false)
        settle()
        sampled.clear()
        return vm
    }

    private fun AnnotationViewModel.tool(tool: EditTool) = setEditTools(editTools.value.copy(chosen = tool))

    private fun AnnotationViewModel.press(from: Offset, to: Offset, hit: FrameHit, moved: Boolean = true) {
        edit.penDown(0, from, pageSize, reach, hit)
        if (moved) edit.dragTo(to)
        edit.penUp(to, moved = moved, cancelled = false)
    }

    private fun AnnotationViewModel.cover(): Cover = covers.value.single()

    private fun AnnotationViewModel.selectedCovers(): Set<Long>? = editSelection.value?.coverIds

    private fun saved() = symbolDao.coverRows.map { Cover(it.id, it.pageIndex, it.left, it.top, it.right, it.bottom, it.colour) }

    @Test fun aDragOnTheSelectedCoverMovesItReSampledInOneStep() = runTest {
        val vm = covered()
        val before = vm.cover()
        paper = grey
        vm.press(Offset(50f, 55f), Offset(80f, 75f), FrameHit.Inside)
        assertEquals(Rect(70f, 60f, 90f, 90f), vm.cover().rect)
        assertEquals(cream, vm.cover().colour, "the old colour until the sample comes")
        assertEquals(setOf(before.id), vm.selectedCovers())
        settle()
        assertEquals(listOf(Rect(70f, 60f, 90f, 90f)), sampled)
        assertEquals(before.copy(left = 70f, top = 60f, right = 90f, bottom = 90f, colour = grey), vm.cover())
        assertEquals(listOf(vm.cover()), saved())
        assertEquals(setOf(before.id), vm.selectedCovers())
        vm.undo()
        settle()
        assertEquals(before, vm.cover())
        assertEquals(listOf(before), saved())
        vm.undo()
        assertTrue(vm.covers.value.isEmpty(), "the move was one step, the drawing the one before")
    }

    @Test fun aFailedReSampleKeepsTheCoversColour() = runTest {
        val vm = covered()
        sampleFails = true
        vm.press(Offset(50f, 55f), Offset(80f, 75f), FrameHit.Inside)
        settle()
        assertEquals(cream, vm.cover().colour)
        assertEquals(Rect(70f, 60f, 90f, 90f), vm.cover().rect)
    }

    @Test fun aDragOnAnUnselectedCoverDrawsANewOne() = runTest {
        val vm = covered()
        vm.press(Offset(150f, 150f), Offset(150f, 150f), FrameHit.Outside, moved = false)
        assertNull(vm.editSelection.value)
        vm.press(Offset(50f, 55f), Offset(80f, 75f), FrameHit.Outside)
        settle()
        assertEquals(2, vm.covers.value.size)
        assertEquals(Rect(40f, 40f, 60f, 70f), vm.covers.value.first().rect)
    }

    @Test fun aMoveStopsAtThePageEdge() = runTest {
        val vm = covered()
        vm.press(Offset(50f, 55f), Offset(400f, -100f), FrameHit.Inside)
        settle()
        assertEquals(Rect(180f, 0f, 200f, 30f), vm.cover().rect)
    }

    @Test fun aStillTapInsideTheFrameKeepsTheSelectionAndMakesNoStep() = runTest {
        val vm = covered()
        val id = vm.cover().id
        vm.press(Offset(50f, 55f), Offset(50f, 55f), FrameHit.Inside, moved = false)
        settle()
        assertEquals(setOf(id), vm.selectedCovers())
        assertTrue(sampled.isEmpty())
        vm.undo()
        assertTrue(vm.covers.value.isEmpty(), "the only step was the drawing")
    }

    @Test fun aTapSelectsACoverAndATapMissingTheSelectedFrameClears() = runTest {
        val vm = covered()
        val id = vm.cover().id
        vm.press(Offset(150f, 150f), Offset(150f, 150f), FrameHit.Outside, moved = false)
        assertNull(vm.editSelection.value)
        vm.press(Offset(50f, 55f), Offset(50f, 55f), FrameHit.Outside, moved = false)
        assertEquals(setOf(id), vm.selectedCovers())
        vm.press(Offset(61f, 55f), Offset(61f, 55f), FrameHit.Outside, moved = false)
        assertNull(vm.editSelection.value, "the selected Cover is skipped when its frame's catch missed")
    }

    @Test fun movingACoverOverASymbolLeavesTheSymbol() = runTest {
        symbolDao.rows += SymbolRow(1, sheetId, 0, "fingering.1", 100f, 60f, 1f, black, null, null, null)
        val vm = covered()
        vm.press(Offset(50f, 55f), Offset(110f, 55f), FrameHit.Inside)
        assertTrue(vm.fadedSymbols.value.isEmpty())
        settle()
        assertEquals(Rect(100f, 40f, 120f, 70f), vm.cover().rect)
        assertEquals(listOf(1L), vm.symbols.value.map { it.id })
        assertEquals(listOf(1L), symbolDao.rows.map { it.id })
    }

    @Test fun deleteRemovesTheSelectedCoverInOneStepAndUndoSelectsItAgain() = runTest {
        val vm = covered()
        val cover = vm.cover()
        vm.deleteSelection()
        settle()
        assertTrue(vm.covers.value.isEmpty())
        assertTrue(saved().isEmpty())
        assertNull(vm.editSelection.value)
        vm.undo()
        settle()
        assertEquals(listOf(cover), vm.covers.value)
        assertEquals(listOf(cover), saved())
        assertEquals(setOf(cover.id), vm.selectedCovers())
    }

    @Test fun deleteAndAMoveWaitWhileASampleRuns() = runTest {
        val vm = covered()
        sampleMillis = 500
        vm.press(Offset(50f, 55f), Offset(80f, 75f), FrameHit.Inside)
        runCurrent()
        vm.deleteSelection()
        assertEquals(1, vm.covers.value.size)
        vm.press(Offset(80f, 75f), Offset(120f, 75f), FrameHit.Inside)
        assertEquals(Rect(70f, 60f, 90f, 90f), vm.cover().rect)
        settle()
        assertEquals(Rect(70f, 60f, 90f, 90f), vm.cover().rect)
        vm.deleteSelection()
        assertTrue(vm.covers.value.isEmpty())
    }

    @Test fun undoReselectsByTool() = runTest {
        val vm = covered()
        val id = vm.cover().id
        vm.press(Offset(50f, 55f), Offset(80f, 75f), FrameHit.Inside)
        settle()
        vm.undo()
        assertEquals(setOf(id), vm.selectedCovers(), "the Cover tool reselects Covers")
        vm.tool(EditTool.Symbol)
        vm.redo()
        assertNull(vm.editSelection.value, "the Symbol tool never selects a Cover")
        vm.tool(EditTool.Lasso)
        vm.undo()
        assertEquals(setOf(id), vm.selectedCovers(), "the Lasso selects any")
    }

    @Test fun closingTheSheetDuringAMovesSampleSavesTheSampledColour() = runTest {
        val store = ViewModelStore()
        val vm = covered(store)
        sampleMillis = 500
        paper = grey
        vm.press(Offset(50f, 55f), Offset(80f, 75f), FrameHit.Inside)
        runCurrent()
        store.clear()
        settle()
        val row = saved().single()
        assertEquals(Rect(70f, 60f, 90f, 90f), row.rect)
        assertEquals(grey, row.colour)
    }

    @Test fun deleteWithNothingSelectedIsNoStep() = runTest {
        val vm = covered()
        vm.press(Offset(150f, 150f), Offset(150f, 150f), FrameHit.Outside, moved = false)
        vm.deleteSelection()
        assertEquals(1, vm.covers.value.size)
        vm.undo()
        assertFalse(vm.canUndo.value)
        assertTrue(vm.covers.value.isEmpty())
    }
}
