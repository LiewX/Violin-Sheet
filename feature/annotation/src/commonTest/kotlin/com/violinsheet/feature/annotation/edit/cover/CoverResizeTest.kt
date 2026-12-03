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
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.TapCycle
import com.violinsheet.feature.annotation.Tool
import com.violinsheet.feature.annotation.edit.EditSelecting
import com.violinsheet.feature.annotation.edit.EditTool
import com.violinsheet.feature.annotation.edit.EditTools
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.noScales
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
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
class CoverResizeTest {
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
    private val page = Rect(Offset.Zero, pageSize)
    private val reach = 2f
    private val cream = 0xFFF3EBD8.toInt()
    private val grey = 0xFFE0E0E0.toInt()
    private val black = 0xFF000000.toInt()

    private var paper = cream
    private var sampleMillis = 0L
    private var sampleFails = false
    private val sampled = mutableListOf<Rect>()

    private val topLeft = FrameHit.Corner(0)
    private val topRight = FrameHit.Corner(1)
    private val bottomRight = FrameHit.Corner(2)
    private val bottomLeft = FrameHit.Corner(3)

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

    private fun TestScope.covered(): AnnotationViewModel {
        val vm = viewModel(ViewModelStore())
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.pickTool(Tool.Symbol)
        vm.pickTool(Tool.Cover)
        vm.edit.penDown(0, Offset(40f, 40f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(60f, 70f))
        vm.edit.penUp(Offset(60f, 70f), moved = true, cancelled = false)
        settle()
        sampled.clear()
        return vm
    }

    private fun AnnotationViewModel.press(from: Offset, to: Offset, hit: FrameHit, moved: Boolean = true) {
        edit.penDown(0, from, pageSize, reach, hit)
        if (moved) edit.dragTo(to)
        edit.penUp(to, moved = moved, cancelled = false)
    }

    private fun AnnotationViewModel.cover(): Cover = covers.value.single()

    private fun saved() = symbolDao.coverRows.map { Cover(it.id, it.pageIndex, it.left, it.top, it.right, it.bottom, it.colour) }

    private val c = Cover(1, 0, 40f, 40f, 60f, 70f, 0)

    @Test fun eachCornerMovesByThePenWithTheOppositeOneFixed() {
        assertEquals(Rect(30f, 35f, 60f, 70f), resizedCover(c, 0, Offset(-10f, -5f), page).rect)
        assertEquals(Rect(40f, 35f, 70f, 70f), resizedCover(c, 1, Offset(10f, -5f), page).rect)
        assertEquals(Rect(40f, 40f, 70f, 75f), resizedCover(c, 2, Offset(10f, 5f), page).rect)
        assertEquals(Rect(30f, 40f, 60f, 75f), resizedCover(c, 3, Offset(-10f, 5f), page).rect)
    }

    @Test fun theAspectIsFree() {
        assertEquals(Rect(40f, 40f, 100f, 70f), resizedCover(c, 2, Offset(40f, 0f), page).rect)
        assertEquals(Rect(40f, 40f, 60f, 150f), resizedCover(c, 2, Offset(0f, 80f), page).rect)
    }

    @Test fun aSideStopsAtTwoPointsWithoutFlipping() {
        assertEquals(Rect(40f, 40f, 42f, 42f), resizedCover(c, 2, Offset(-100f, -100f), page).rect)
        assertEquals(Rect(58f, 68f, 60f, 70f), resizedCover(c, 0, Offset(100f, 100f), page).rect)
    }

    @Test fun aCornerStopsAtThePageEdge() {
        assertEquals(Rect(40f, 40f, 200f, 300f), resizedCover(c, 2, Offset(500f, 500f), page).rect)
        assertEquals(Rect(0f, 0f, 60f, 70f), resizedCover(c, 0, Offset(-500f, -500f), page).rect)
    }

    @Test fun aCoverThinnerThanTheMinimumAtThePageEdgeStaysOnThePage() {
        val thin = Cover(1, 0, 0f, 0f, 1f, 1f, 0)
        assertEquals(Rect(0f, 0f, 1f, 1f), resizedCover(thin, 0, Offset(5f, 5f), page).rect)
    }

    @Test fun aCornerDragResizesReSampledInOneStepAndUndoRestores() = runTest {
        val vm = covered()
        val before = vm.cover()
        paper = grey
        vm.edit.penDown(0, Offset(62f, 72f), pageSize, reach, bottomRight)
        vm.edit.dragTo(Offset(102f, 92f))
        assertEquals(before, vm.cover(), "the stored Cover waits for the lift")
        assertEquals(Rect(40f, 40f, 100f, 90f), vm.editSelection.value?.reshapedCover?.rect)
        assertEquals(Offset(70f, 65f), vm.editSelection.value?.frame?.center, "the frame follows the reshaped Cover")
        assertEquals(Size(30f, 25f), vm.editSelection.value?.frame?.halfSize)
        vm.edit.penUp(Offset(102f, 92f), moved = true, cancelled = false)
        assertEquals(Rect(40f, 40f, 100f, 90f), vm.cover().rect)
        assertEquals(cream, vm.cover().colour, "the old colour until the sample comes")
        assertNull(vm.editSelection.value?.reshapedCover)
        settle()
        assertEquals(listOf(Rect(40f, 40f, 100f, 90f)), sampled)
        assertEquals(before.copy(right = 100f, bottom = 90f, colour = grey), vm.cover())
        assertEquals(listOf(vm.cover()), saved())
        assertEquals(setOf(before.id), vm.editSelection.value?.coverIds)
        vm.undo()
        settle()
        assertEquals(before, vm.cover())
        assertEquals(listOf(before), saved())
        assertEquals(setOf(before.id), vm.editSelection.value?.coverIds)
        vm.undo()
        assertTrue(vm.covers.value.isEmpty(), "the resize was one step, the drawing the one before")
    }

    @Test fun theTopLeftCornerDraggedInKeepsTheBottomRight() = runTest {
        val vm = covered()
        vm.press(Offset(38f, 38f), Offset(48f, 53f), topLeft)
        settle()
        assertEquals(Rect(50f, 55f, 60f, 70f), vm.cover().rect)
    }

    @Test fun theOtherCornersResizeToo() = runTest {
        val vm = covered()
        vm.press(Offset(62f, 38f), Offset(72f, 28f), topRight)
        settle()
        assertEquals(Rect(40f, 30f, 70f, 70f), vm.cover().rect)
        vm.press(Offset(38f, 72f), Offset(28f, 82f), bottomLeft)
        settle()
        assertEquals(Rect(30f, 30f, 70f, 80f), vm.cover().rect)
    }

    @Test fun aFailedReSampleKeepsTheCoversColour() = runTest {
        val vm = covered()
        sampleFails = true
        vm.press(Offset(62f, 72f), Offset(72f, 82f), bottomRight)
        settle()
        assertEquals(Cover(vm.cover().id, 0, 40f, 40f, 70f, 80f, cream), vm.cover())
    }

    @Test fun aStillTapOnACornerIsNoStep() = runTest {
        val vm = covered()
        val before = vm.cover()
        vm.press(Offset(62f, 72f), Offset(62f, 72f), bottomRight, moved = false)
        settle()
        assertEquals(before, vm.cover())
        assertTrue(sampled.isEmpty())
        assertEquals(setOf(before.id), vm.editSelection.value?.coverIds)
        vm.undo()
        assertTrue(vm.covers.value.isEmpty(), "the only step was the drawing")
    }

    @Test fun aCancelledCornerDragIsNoStep() = runTest {
        val vm = covered()
        val before = vm.cover()
        vm.edit.penDown(0, Offset(62f, 72f), pageSize, reach, bottomRight)
        vm.edit.dragTo(Offset(100f, 100f))
        vm.edit.penUp(Offset(100f, 100f), moved = true, cancelled = true)
        settle()
        assertEquals(before, vm.cover())
        assertNull(vm.editSelection.value?.reshapedCover)
        assertFalse(vm.canRedo.value)
        vm.undo()
        assertTrue(vm.covers.value.isEmpty())
    }

    @Test fun resizingOverASymbolNeverErasesIt() = runTest {
        symbolDao.rows += SymbolRow(1, sheetId, 0, "fingering.1", 100f, 60f, 1f, black, null, null, null)
        val vm = covered()
        vm.press(Offset(62f, 72f), Offset(132f, 72f), bottomRight)
        assertTrue(vm.fadedSymbols.value.isEmpty())
        settle()
        assertEquals(Rect(40f, 40f, 130f, 70f), vm.cover().rect)
        assertEquals(listOf(1L), vm.symbols.value.map { it.id })
        assertEquals(listOf(1L), symbolDao.rows.map { it.id })
    }

    @Test fun aResizeWaitsWhileASampleRuns() = runTest {
        val vm = covered()
        sampleMillis = 500
        vm.press(Offset(62f, 72f), Offset(72f, 82f), bottomRight)
        runCurrent()
        vm.press(Offset(72f, 82f), Offset(92f, 92f), bottomRight)
        assertEquals(Rect(40f, 40f, 70f, 80f), vm.cover().rect)
        settle()
        assertEquals(Rect(40f, 40f, 70f, 80f), vm.cover().rect)
    }

    @Test fun oneCoverAloneHasHandlesButSeveralOrMixedHaveNone() {
        val selecting = EditSelecting(MutableStateFlow(emptyList()), { Tool.Cover }, { EditTool.Cover }, MutableStateFlow(EditTools()), { 1f }, TapCycle(), { emptySet() }, { emptyList() })
        val other = c.copy(id = 2, left = 80f, right = 90f)
        val fingering = Symbol(3, 0, "fingering.1", 100f, 60f, 1f, black)
        assertTrue(selecting.selectionWith(emptyList(), listOf(c)).resizable)
        assertFalse(selecting.selectionWith(emptyList(), listOf(c, other)).resizable)
        assertFalse(selecting.selectionWith(listOf(fingering), listOf(c)).resizable)
    }
}
