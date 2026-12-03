package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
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
import com.violinsheet.core.data.symbol.CoverRow
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.Tool
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.SymbolGroup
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
class EditTapCycleTest {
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
    private var nextId = 100L
    private val pageSize = Size(200f, 300f)
    private val reach = 2f
    private val cream = 0xFFF3EBD8.toInt()
    private val onAll = Offset(70f, 80f)
    private val onCovers = Offset(45f, 45f)
    private val symbol = "symbol 3"
    private val upper = "cover 2"
    private val lower = "cover 1"
    private var sampleMillis = 0L

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun TestScope.stacked(): AnnotationViewModel {
        symbolDao.coverRows.clear()
        symbolDao.rows.clear()
        symbolDao.coverRows += CoverRow(1, 7, 0, 40f, 40f, 100f, 100f, cream)
        symbolDao.coverRows += CoverRow(2, 7, 0, 35f, 35f, 105f, 105f, cream)
        symbolDao.rows += SymbolRow(3, 7, 0, "fingering.1", onAll.x, onAll.y, 1f, 0xFF000000.toInt(), null, null, null)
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
        vm.pickTool(Tool.Symbol)
        vm.pickTool(Tool.Lasso)
        return vm
    }

    private fun AnnotationViewModel.tap(at: Offset = onAll, hit: FrameHit = FrameHit.Inside): List<String> {
        val frameHit = if (editSelection.value == null) FrameHit.Outside else hit
        if (edit.penDown(0, at, pageSize, reach, frameHit)) edit.loopTapped(0, at, reach)
        else edit.penUp(at, moved = false, cancelled = false)
        return picked()
    }

    private fun AnnotationViewModel.picked(): List<String> =
        editSelection.value?.let { s -> s.ids.map { "symbol $it" } + s.coverIds.map { "cover $it" } }.orEmpty()

    private fun AnnotationViewModel.drag(to: Offset, end: Offset = to) {
        edit.penDown(0, onAll, pageSize, reach, FrameHit.Inside)
        edit.dragTo(to)
        edit.dragTo(end)
        edit.penUp(end, moved = true, cancelled = false)
    }

    private fun TestScope.onTheUpperCover(): AnnotationViewModel = stacked().also {
        it.tap()
        assertEquals(listOf(upper), it.tap())
    }

    @Test fun tapsGoFromTheSymbolThroughTheCoversAndBackWithNoStep() = runTest {
        val vm = stacked()
        assertEquals(listOf(symbol, upper, lower, symbol, upper), List(5) { vm.tap().single() })
        assertFalse(vm.canUndo.value)
        assertTrue(vm.editSelection.value!!.resizable)
    }

    @Test fun theSecondTapCyclesWhereverItHitsTheFrame() = runTest {
        for (hit in listOf(FrameHit.Inside, FrameHit.Corner(0), FrameHit.Outside)) {
            val vm = stacked()
            vm.tap()
            assertEquals(listOf(upper), vm.tap(onAll + Offset(1f, 0f), hit), "$hit")
            assertEquals(listOf(lower), vm.tap(onAll, hit), "$hit")
        }
    }

    @Test fun aSecondTapOffTheFrameThatStartsALoopCycles() = runTest {
        val vm = stacked()
        assertEquals(listOf(upper), vm.tap(onCovers))
        assertTrue(vm.edit.penDown(0, onCovers, pageSize, reach, FrameHit.Outside), "a loop starts")
        assertNull(vm.editSelection.value)
        vm.edit.loopTapped(0, onCovers, reach)
        assertEquals(listOf(lower), vm.picked())
    }

    @Test fun aDragMovesTheSelectedLowerItemAloneAndTheCycleRestarts() = runTest {
        val vm = onTheUpperCover()
        vm.drag(Offset(80f, 80f))
        settle()
        assertEquals(45f, vm.covers.value.single { it.id == 2L }.left)
        assertEquals(40f, vm.covers.value.single { it.id == 1L }.left)
        assertEquals(onAll.x, vm.symbols.value.single().x)
        assertEquals(listOf(upper), vm.picked())
        assertEquals(listOf(symbol), vm.tap())
    }

    @Test fun aDragBackToWhereItBeganRestartsTheCycle() = runTest {
        val vm = onTheUpperCover()
        vm.drag(Offset(80f, 80f), onAll)
        assertFalse(vm.canUndo.value)
        assertEquals(listOf(upper), vm.picked())
        assertEquals(listOf(symbol), vm.tap())
    }

    @Test fun undoAndRedoRestartTheCycle() = runTest {
        val vm = onTheUpperCover()
        vm.drag(Offset(72f, 80f))
        settle()
        vm.tap()
        assertEquals(listOf(upper), vm.tap())
        vm.undo()
        settle()
        assertEquals(listOf(symbol), vm.tap())
        assertEquals(listOf(upper), vm.tap())
        vm.redo()
        settle()
        assertEquals(listOf(symbol), vm.tap())
    }

    @Test fun aTapElsewhereRestartsTheCycle() = runTest {
        val vm = onTheUpperCover()
        vm.tap(onCovers)
        assertEquals(listOf(symbol), vm.tap())
    }

    @Test fun aFingerTapAToolChangeALoopAndAPageTurnRestartTheCycle() = runTest {
        val resets = mapOf<String, (AnnotationViewModel) -> Unit>(
            "finger tap" to { it.onFingerTap() },
            "tool change" to {
                it.pickTool(Tool.Symbol)
                it.pickTool(Tool.Lasso)
            },
            "loop" to {
                val loop = listOf(Offset(150f, 200f), Offset(180f, 200f), Offset(180f, 230f))
                it.edit.penDown(0, loop.first(), pageSize, reach, FrameHit.Outside)
                it.edit.loopDone(0, loop)
            },
            "page turn" to { it.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize)) },
        )
        for ((name, reset) in resets) {
            val vm = onTheUpperCover()
            reset(vm)
            assertEquals(listOf(symbol), vm.tap(), name)
        }
    }

    @Test fun theSamePagesShownAgainKeepTheCycle() = runTest {
        val vm = onTheUpperCover()
        vm.onVisiblePages(mapOf(0 to pageSize))
        assertEquals(listOf(lower), vm.tap())
    }

    @Test fun aCancelledPressThatSelectedAnotherSymbolRestartsTheCycle() = runTest {
        val vm = onTheUpperCover()
        vm.edit.penDown(0, onAll, pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(onAll, moved = false, cancelled = true)
        assertEquals(listOf(symbol), vm.picked())
        assertEquals(listOf(symbol), vm.tap(), "from the top again")
        vm.edit.penDown(0, onAll, pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(onAll, moved = false, cancelled = true)
        assertEquals(listOf(upper), vm.tap(), "the same Symbol again changes nothing")
    }

    @Test fun aCancelledOrLostLiftNeverCycles() = runTest {
        val vm = onTheUpperCover()
        vm.edit.penDown(0, onAll, pageSize, reach, FrameHit.Inside)
        vm.edit.penUp(onAll, moved = false, cancelled = true)
        assertEquals(listOf(upper), vm.picked(), "cancelled")
        assertEquals(listOf(lower), vm.tap(), "a palm doesn't restart the cycle")
        vm.edit.penDown(0, onAll, pageSize, reach, FrameHit.Inside)
        vm.edit.penUp(onAll, moved = true, cancelled = false)
        assertEquals(listOf(lower), vm.picked(), "lost")
    }

    @Test fun aSelectionClearedDuringThePressPicksNothing() = runTest {
        val vm = onTheUpperCover()
        vm.edit.penDown(0, onAll, pageSize, reach, FrameHit.Inside)
        vm.edit.clearSelection()
        vm.edit.penUp(onAll, moved = false, cancelled = false)
        assertNull(vm.editSelection.value)
        assertEquals(listOf(symbol), vm.tap())
    }

    @Test fun aTapInsideAMultipleSelectionChangesNothing() = runTest {
        val vm = stacked()
        val loop = listOf(Offset(20f, 20f), Offset(120f, 20f), Offset(120f, 120f), Offset(20f, 120f))
        vm.edit.penDown(0, loop.first(), pageSize, reach, FrameHit.Outside)
        vm.edit.loopDone(0, loop)
        val before = vm.editSelection.value
        assertEquals(3, vm.picked().size)
        repeat(2) { vm.tap() }
        assertEquals(before, vm.editSelection.value)
    }

    @Test fun aTapOnNothingInsideTheFrameKeepsTheSelection() = runTest {
        val vm = stacked()
        vm.tap()
        val before = vm.editSelection.value
        vm.tap(Offset(150f, 200f), FrameHit.Inside)
        assertEquals(before, vm.editSelection.value)
    }

    @Test fun aSymbolWhoseMoveWaitsForItsColourIsNotInTheStack() = runTest {
        val vm = stacked()
        val loop = listOf(Offset(20f, 20f), Offset(120f, 20f), Offset(120f, 120f), Offset(20f, 120f))
        vm.edit.penDown(0, loop.first(), pageSize, reach, FrameHit.Outside)
        vm.edit.loopDone(0, loop)
        sampleMillis = 500
        vm.drag(Offset(71f, 80f))
        vm.edit.penDown(0, Offset(150f, 200f), pageSize, reach, FrameHit.Outside)
        vm.edit.loopTapped(0, onAll, reach)
        assertEquals(listOf(upper), vm.picked())
    }

    @Test fun theSymbolAndCoverToolsDoNotCycle() = runTest {
        val vm = stacked()
        vm.pickTool(Tool.Symbol)
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Fingering))
        repeat(3) { assertEquals(listOf(symbol), vm.tap()) }
        vm.pickTool(Tool.Cover)
        repeat(3) {
            vm.tap(onCovers)
            assertEquals(listOf(upper), vm.picked())
        }
        assertFalse(vm.canUndo.value)
    }
}
