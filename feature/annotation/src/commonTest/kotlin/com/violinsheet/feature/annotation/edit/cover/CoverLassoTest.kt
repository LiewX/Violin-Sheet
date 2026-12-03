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
class CoverLassoTest {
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
    private val red = 0xFFD32F2F.toInt()

    private var paper = cream
    private var sampleMillis = 0L
    private val sampled = mutableListOf<Rect>()

    private val loop = listOf(Offset(30f, 30f), Offset(130f, 30f), Offset(130f, 80f), Offset(30f, 80f))

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun coverRow(id: Long, left: Float, top: Float, right: Float, bottom: Float) =
        CoverRow(id, sheetId, 0, left, top, right, bottom, cream)

    private fun fingering(id: Long, x: Float, y: Float) = SymbolRow(id, sheetId, 0, "fingering.1", x, y, 1f, black, null, null, null)

    private fun TestScope.lasso(): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(FakeInkDao(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                    samplePaper = { _, _, rect ->
                        sampled += rect
                        delay(sampleMillis)
                        paper
                    },
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.setMode(Mode.Edit)
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Lasso))
        return vm
    }

    private fun TestScope.seeded(): AnnotationViewModel {
        symbolDao.coverRows += coverRow(1, 40f, 40f, 60f, 70f)
        symbolDao.coverRows += coverRow(2, 120f, 40f, 160f, 70f)
        symbolDao.rows += fingering(3, 100f, 60f)
        return lasso()
    }

    private fun AnnotationViewModel.loopAround(points: List<Offset>) {
        assertTrue(edit.penDown(0, points.first(), pageSize, reach, FrameHit.Outside), "a loop starts")
        edit.loopDone(0, points)
    }

    private fun AnnotationViewModel.coverById(id: Long): Cover = covers.value.single { it.id == id }

    private fun saved() = symbolDao.coverRows.map { Cover(it.id, it.pageIndex, it.left, it.top, it.right, it.bottom, it.colour) }

    private fun TestScope.fingeringOnASelectedCover(tool: EditTool = EditTool.Lasso): AnnotationViewModel {
        symbolDao.coverRows += coverRow(1, 40f, 40f, 100f, 100f)
        symbolDao.rows += fingering(3, 70f, 80f)
        val vm = lasso()
        vm.setEditTools(vm.editTools.value.copy(chosen = tool))
        if (tool == EditTool.Lasso) {
            vm.edit.loopTapped(0, Offset(45f, 45f), reach)
        } else {
            vm.edit.penDown(0, Offset(45f, 45f), pageSize, reach, FrameHit.Outside)
            vm.edit.penUp(Offset(45f, 45f), moved = false, cancelled = false)
        }
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        return vm
    }

    @Test fun aLassoTapOnASymbolOverTheSelectedCoverSelectsTheSymbol() = runTest {
        for (hit in listOf(FrameHit.Inside, FrameHit.Corner(0))) {
            symbolDao.coverRows.clear()
            symbolDao.rows.clear()
            val vm = fingeringOnASelectedCover()
            vm.edit.penDown(0, Offset(70f, 80f), pageSize, reach, hit)
            vm.edit.penUp(Offset(70f, 80f), moved = false, cancelled = false)
            assertEquals(setOf(3L), vm.editSelection.value?.ids, "$hit")
            assertEquals(emptySet(), vm.editSelection.value?.coverIds, "$hit")
            assertFalse(vm.canUndo.value, "a tap is no step")
        }
    }

    @Test fun aCoverToolTapOnASymbolOverTheSelectedCoverClearsTheSelection() = runTest {
        val vm = fingeringOnASelectedCover(EditTool.Cover)
        vm.edit.penDown(0, Offset(70f, 80f), pageSize, reach, FrameHit.Inside)
        vm.edit.penUp(Offset(70f, 80f), moved = false, cancelled = false)
        assertNull(vm.editSelection.value)
        assertEquals(1, vm.covers.value.size)
    }

    @Test fun aDragFromASymbolOverTheSelectedCoverMovesTheCoverAlone() = runTest {
        val vm = fingeringOnASelectedCover()
        vm.edit.penDown(0, Offset(70f, 80f), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(90f, 80f))
        vm.edit.penUp(Offset(90f, 80f), moved = true, cancelled = false)
        settle()
        assertEquals(60f, vm.coverById(1).left)
        assertEquals(70f, vm.symbols.value.single().x)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
    }

    @Test fun onlyAStillLiftOnASymbolTakesTheTapFromTheSelectedCover() = runTest {
        val vm = fingeringOnASelectedCover()
        vm.edit.penDown(0, Offset(70f, 80f), pageSize, reach, FrameHit.Inside)
        vm.edit.penUp(Offset(70f, 80f), moved = false, cancelled = true)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds, "a palm")
        vm.edit.penDown(0, Offset(70f, 80f), pageSize, reach, FrameHit.Inside)
        vm.edit.penUp(Offset(70f, 80f), moved = true, cancelled = false)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds, "a lost lift")
        vm.edit.penDown(0, Offset(45f, 45f), pageSize, reach, FrameHit.Inside)
        vm.edit.penUp(Offset(45f, 45f), moved = false, cancelled = false)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds, "a tap beside the Symbol")
    }

    @Test fun aCornerDragFromASymbolOverTheSelectedCoverResizesTheCoverAlone() = runTest {
        val vm = fingeringOnASelectedCover()
        val before = vm.coverById(1).rect
        vm.edit.penDown(0, Offset(70f, 80f), pageSize, reach, FrameHit.Corner(0))
        vm.edit.dragTo(Offset(80f, 90f))
        vm.edit.penUp(Offset(80f, 90f), moved = true, cancelled = false)
        settle()
        assertTrue(vm.coverById(1).rect.size != before.size, "resized")
        assertEquals(70f, vm.symbols.value.single().x)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
    }

    @Test fun aSelectionClearedDuringThePressSelectsNothingAtTheLift() = runTest {
        val vm = fingeringOnASelectedCover()
        vm.edit.penDown(0, Offset(70f, 80f), pageSize, reach, FrameHit.Inside)
        vm.edit.clearSelection()
        vm.edit.penUp(Offset(70f, 80f), moved = false, cancelled = false)
        assertNull(vm.editSelection.value)
    }

    @Test fun aLoopSelectsTheSymbolsAndCoversWhollyInside() = runTest {
        val vm = seeded()
        vm.loopAround(loop)
        val selection = vm.editSelection.value!!
        assertEquals(setOf(3L), selection.ids)
        assertEquals(setOf(1L), selection.coverIds)
        assertFalse(selection.resizable, "handles only for a single selection")
        assertEquals(40f, selection.frame.center.x - selection.frame.halfSize.width, "the frame holds the Cover")
        assertTrue(selection.frame.center.x + selection.frame.halfSize.width > 100f, "and the fingering")
    }

    @Test fun aLoopHoldingOnlyACoverSelectsIt() = runTest {
        val vm = seeded()
        vm.loopAround(listOf(Offset(35f, 35f), Offset(65f, 35f), Offset(65f, 75f), Offset(35f, 75f)))
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        assertTrue(vm.editSelection.value!!.ids.isEmpty())
        assertTrue(vm.editSelection.value!!.resizable, "one Cover alone has handles")
    }

    @Test fun aLoopStartsOnAnUnselectedCover() = runTest {
        val vm = seeded()
        assertTrue(vm.edit.penDown(0, Offset(50f, 55f), pageSize, reach, FrameHit.Outside))
        assertNull(vm.editSelection.value)
        vm.edit.loopDone(0, listOf(Offset(50f, 55f), Offset(50f, 30f), Offset(130f, 30f), Offset(130f, 80f), Offset(50f, 80f)))
        assertEquals(setOf(3L), vm.editSelection.value?.ids, "the loop catches the fingering")
        assertTrue(vm.editSelection.value!!.coverIds.isEmpty(), "the loop passes only one end of the Cover it started on")
    }

    @Test fun aStillLiftSelectsTheTopmostCover() = runTest {
        symbolDao.coverRows += coverRow(1, 40f, 40f, 60f, 70f)
        symbolDao.coverRows += coverRow(2, 45f, 45f, 80f, 80f)
        val vm = lasso()
        assertTrue(vm.edit.penDown(0, Offset(52f, 52f), pageSize, reach, FrameHit.Outside))
        vm.edit.loopTapped(0, Offset(52f, 52f), reach)
        assertEquals(setOf(2L), vm.editSelection.value?.coverIds)
        assertTrue(vm.editSelection.value!!.resizable)
        assertFalse(vm.canUndo.value, "selecting is no step")
    }

    @Test fun aStillLiftOnEmptyPageSelectsNothing() = runTest {
        val vm = seeded()
        vm.edit.loopTapped(0, Offset(52f, 52f), reach)
        assertTrue(vm.edit.penDown(0, Offset(150f, 200f), pageSize, reach, FrameHit.Outside))
        vm.edit.loopTapped(0, Offset(150f, 200f), reach)
        assertNull(vm.editSelection.value)
    }

    @Test fun aSymbolOverACoverTakesTheTap() = runTest {
        symbolDao.coverRows += coverRow(1, 40f, 40f, 60f, 70f)
        symbolDao.rows += fingering(3, 50f, 55f)
        val vm = lasso()
        assertFalse(vm.edit.penDown(0, Offset(50f, 52f), pageSize, reach, FrameHit.Outside), "no loop: the Symbol is caught")
        vm.edit.penUp(Offset(50f, 52f), moved = false, cancelled = false)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        assertTrue(vm.editSelection.value!!.coverIds.isEmpty())
    }

    @Test fun aMixedMoveStopsAtThePageEdgeReSamplesAndIsOneStep() = runTest {
        val vm = seeded()
        vm.loopAround(loop)
        val frame = vm.editSelection.value!!.frame
        paper = grey
        vm.edit.penDown(0, Offset(80f, 55f), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(480f, 55f))
        vm.edit.penUp(Offset(480f, 55f), moved = true, cancelled = false)
        val delta = 200f - (frame.center.x + frame.halfSize.width)
        assertEquals(Rect(40f + delta, 40f, 60f + delta, 70f), vm.coverById(1).rect, "stopped where the frame meets the edge")
        assertEquals(100f + delta, vm.symbols.value.single().x, 0.01f, "the Symbol moved by the same delta")
        assertEquals(cream, vm.coverById(1).colour, "the old colour until the sample comes")
        settle()
        assertEquals(listOf(vm.coverById(1).rect), sampled, "only the moved Cover is sampled")
        assertEquals(grey, vm.coverById(1).colour)
        assertEquals(cream, vm.coverById(2).colour)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        assertEquals(2, vm.covers.value.size)
        assertEquals(1, vm.symbols.value.size, "a move never erases Symbols")
        vm.undo()
        settle()
        assertEquals(Rect(40f, 40f, 60f, 70f), vm.coverById(1).rect)
        assertEquals(cream, vm.coverById(1).colour)
        assertEquals(100f, vm.symbols.value.single().x)
        assertFalse(vm.canUndo.value, "the move was one step")
    }

    @Test fun aStillTapInsideAMixedFrameKeepsTheFrame() = runTest {
        val vm = seeded()
        vm.loopAround(loop)
        val before = vm.editSelection.value
        vm.edit.penDown(0, Offset(80f, 55f), pageSize, reach, FrameHit.Inside)
        vm.edit.penUp(Offset(80f, 55f), moved = false, cancelled = false)
        assertEquals(before, vm.editSelection.value)
        assertFalse(vm.canUndo.value)
    }

    @Test fun aMixedDeleteIsOneStepAndUndoSelectsBoth() = runTest {
        val vm = seeded()
        vm.loopAround(loop)
        vm.deleteSelection()
        settle()
        assertEquals(listOf(2L), vm.covers.value.map { it.id })
        assertTrue(vm.symbols.value.isEmpty())
        assertEquals(listOf(2L), saved().map { it.id })
        assertTrue(symbolDao.rows.isEmpty())
        vm.undo()
        settle()
        assertEquals(listOf(1L, 2L), vm.covers.value.map { it.id })
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        assertFalse(vm.canUndo.value)
    }

    @Test fun recolourChangesOnlyTheSymbolsAndKeepsTheCoversSelected() = runTest {
        val vm = seeded()
        vm.loopAround(loop)
        vm.recolourSymbols(red)
        settle()
        assertEquals(red, vm.symbols.value.single().colour)
        assertEquals(cream, vm.coverById(1).colour)
        assertEquals(cream, saved().single { it.id == 1L }.colour)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        vm.undo()
        settle()
        assertEquals(black, vm.symbols.value.single().colour)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
    }

    @Test fun recolourWithOnlyCoversSelectedIsNoStep() = runTest {
        val vm = seeded()
        vm.edit.loopTapped(0, Offset(50f, 55f), reach)
        vm.recolourSymbols(red)
        settle()
        assertEquals(cream, vm.coverById(1).colour)
        assertFalse(vm.canUndo.value)
    }

    @Test fun aLassoCornerOfASingleCoverResizesIt() = runTest {
        val vm = seeded()
        vm.edit.loopTapped(0, Offset(50f, 55f), reach)
        vm.edit.penDown(0, Offset(60f, 70f), pageSize, reach, FrameHit.Corner(2))
        vm.edit.dragTo(Offset(80f, 90f))
        vm.edit.penUp(Offset(80f, 90f), moved = true, cancelled = false)
        settle()
        assertEquals(Rect(40f, 40f, 80f, 90f), vm.coverById(1).rect)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        vm.undo()
        assertEquals(Rect(40f, 40f, 60f, 70f), vm.coverById(1).rect)
    }

    @Test fun theEraserTakesASymbolOnACoverAndLeavesTheCover() = runTest {
        symbolDao.coverRows += coverRow(1, 40f, 40f, 60f, 70f)
        symbolDao.rows += fingering(3, 50f, 55f)
        val vm = lasso()
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Eraser))
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(42f, 55f), reach)
        vm.edit.eraseAt(0, Offset(58f, 55f), reach)
        vm.edit.endErase(cancelled = false)
        settle()
        assertTrue(vm.symbols.value.isEmpty())
        assertEquals(listOf(1L), vm.covers.value.map { it.id })
        assertEquals(listOf(1L), saved().map { it.id })
    }

    @Test fun aSideButtonEraseOverASelectedCoverClearsTheSelectionAndLeavesTheCover() = runTest {
        val vm = seeded()
        vm.edit.loopTapped(0, Offset(50f, 55f), reach)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        vm.edit.beginErase()
        assertNull(vm.editSelection.value)
        vm.edit.eraseAt(0, Offset(40f, 55f), reach)
        vm.edit.eraseAt(0, Offset(60f, 55f), reach)
        vm.edit.endErase(cancelled = false)
        settle()
        assertEquals(listOf(1L, 2L), vm.covers.value.map { it.id })
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
        assertFalse(vm.canUndo.value, "nothing was erased")
    }

    @Test fun aLoopSelectsTheCoverItStartsOnWhenItGoesAroundIt() = runTest {
        val vm = seeded()
        val around = listOf(
            Offset(50f, 55f), Offset(50f, 30f), Offset(130f, 30f), Offset(130f, 80f), Offset(30f, 80f), Offset(30f, 35f), Offset(45f, 30f),
        )
        vm.loopAround(around)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
    }

    @Test fun aLoopThatEndsBackOnItsStartCoverFromAnotherSideSelectsIt() = runTest {
        val vm = seeded()
        vm.loopAround(
            listOf(Offset(50f, 55f), Offset(50f, 35f), Offset(70f, 35f), Offset(70f, 80f), Offset(30f, 80f), Offset(30f, 55f), Offset(45f, 55f)),
        )
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        assertTrue(vm.editSelection.value!!.ids.isEmpty())
    }

    @Test fun aLoopThatMissesTheFarEndOfItsStartCoverDoesNotSelectIt() = runTest {
        val vm = seeded()
        vm.loopAround(listOf(Offset(122f, 55f), Offset(122f, 30f), Offset(170f, 30f), Offset(170f, 80f), Offset(122f, 80f)))
        assertNull(vm.editSelection.value)
    }

    private fun TestScope.mixedMoveWithTheSampleRunning(): AnnotationViewModel {
        val vm = seeded()
        vm.loopAround(loop)
        sampleMillis = 500
        vm.edit.penDown(0, Offset(80f, 55f), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(80f, 155f))
        vm.edit.penUp(Offset(80f, 155f), moved = true, cancelled = false)
        runCurrent()
        return vm
    }

    private fun AnnotationViewModel.assertTheMoveIsOneStep() {
        assertEquals(listOf(3L to 160f), symbols.value.map { it.id to it.y })
        assertEquals(listOf(3L to 160f), symbolDao.rows.map { it.id to it.y })
        undo()
        assertEquals(listOf(3L to 60f), symbols.value.map { it.id to it.y })
        assertEquals(Rect(40f, 40f, 60f, 70f), coverById(1).rect)
        assertFalse(canUndo.value)
    }

    @Test fun anEraseBeforeTheSampleArrivesLeavesTheMovedSymbol() = runTest {
        val vm = mixedMoveWithTheSampleRunning()
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(100f, 160f), reach)
        vm.edit.endErase(cancelled = false)
        settle()
        vm.assertTheMoveIsOneStep()
    }

    @Test fun anEraseRunningWhenTheSampleArrivesTakesTheSymbolOnlyAfterTheStep() = runTest {
        val vm = mixedMoveWithTheSampleRunning()
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(100f, 160f), reach)
        settle()
        vm.edit.endErase(cancelled = false)
        settle()
        vm.assertTheMoveIsOneStep()
    }

    @Test fun anEraseBeforeTheSampleArrivesTakesOtherSymbols() = runTest {
        symbolDao.rows += fingering(4, 180f, 250f)
        val vm = mixedMoveWithTheSampleRunning()
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(180f, 250f), reach)
        vm.edit.endErase(cancelled = false)
        settle()
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
        assertEquals(listOf(3L), symbolDao.rows.map { it.id })
    }

    @Test fun aDragOfTheMovedSymbolBeforeTheSampleArrivesDoesNothing() = runTest {
        val vm = mixedMoveWithTheSampleRunning()
        vm.clearSelection()
        vm.edit.penDown(0, Offset(100f, 160f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(150f, 250f))
        vm.edit.penUp(Offset(150f, 250f), moved = true, cancelled = false)
        settle()
        vm.assertTheMoveIsOneStep()
    }

    @Test fun aFrameDragOfTheMovedSymbolAloneBeforeTheSampleArrivesDoesNothing() = runTest {
        val vm = mixedMoveWithTheSampleRunning()
        vm.loopAround(listOf(Offset(80f, 130f), Offset(130f, 130f), Offset(130f, 190f), Offset(80f, 190f)))
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        vm.edit.penDown(0, Offset(100f, 160f), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(150f, 250f))
        vm.edit.penUp(Offset(150f, 250f), moved = true, cancelled = false)
        settle()
        vm.assertTheMoveIsOneStep()
    }

    @Test fun aCoverDrawnOverTheMovedSymbolBeforeTheSampleArrivesIsNotStarted() = runTest {
        val vm = mixedMoveWithTheSampleRunning()
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Cover))
        vm.edit.penDown(0, Offset(80f, 130f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(130f, 190f))
        vm.edit.penUp(Offset(130f, 190f), moved = true, cancelled = false)
        settle()
        assertEquals(listOf(1L, 2L), vm.covers.value.map { it.id })
        vm.assertTheMoveIsOneStep()
    }
}
