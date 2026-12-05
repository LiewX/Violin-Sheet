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
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.Tool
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CoverPasteTest {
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

    private var paper = grey
    private var sampleMillis = 500L
    private var sampleFails = false
    private val samples = mutableListOf<Pair<Int, Rect>>()

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun box(l: Float, t: Float, r: Float, b: Float) = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))

    private fun fingering(id: Long, x: Float, y: Float) = SymbolRow(id, sheetId, 0, "fingering.1", x, y, 1f, black, null, null, null)

    private fun TestScope.viewModel(): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(FakeInkDao(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                    samplePaper = { pageIndex, _, rect ->
                        samples += pageIndex to rect
                        delay(sampleMillis)
                        check(!sampleFails) { "render failed" }
                        paper
                    },
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.pickTool(Tool.Symbol)
        vm.pickTool(Tool.Lasso)
        return vm
    }

    private fun TestScope.seeded(): AnnotationViewModel {
        symbolDao.coverRows += CoverRow(1, sheetId, 0, 40f, 40f, 100f, 100f, cream)
        symbolDao.rows += fingering(3, 70f, 80f)
        return viewModel()
    }

    private fun AnnotationViewModel.copied(points: List<Offset>) {
        assertTrue(edit.penDown(0, points.first(), pageSize, reach, FrameHit.Outside), "a loop starts")
        edit.loopDone(0, points)
        assertNotNull(editSelection.value)
        copySelection()
        assertTrue(canPaste.value)
    }

    private fun AnnotationViewModel.pastedOn(page: Int) {
        onPenDown(page)
        paste()
    }

    private fun AnnotationViewModel.newest(): Symbol = symbols.value.maxBy { it.id }

    private fun AnnotationViewModel.newestCover(): Cover = covers.value.maxBy { it.id }

    private fun savedColours() = symbolDao.coverRows.associate { it.id to it.colour }

    @Test fun aPastedCoverTakesTheSampledColourAndIsOneStepOnceItArrives() = runTest {
        val vm = seeded()
        vm.copied(box(30f, 30f, 110f, 110f))
        vm.pastedOn(1)
        val cover = vm.newestCover()
        assertEquals(1, cover.pageIndex)
        assertEquals(cream, cover.colour, "the copied colour until the sample comes")
        assertFalse(vm.canUndo.value, "no step before the colour arrives")
        assertEquals(setOf(cover.id), vm.editSelection.value?.coverIds)
        settle()
        assertEquals(listOf(1 to cover.rect), samples, "the pasted spot is sampled")
        assertEquals(grey, vm.newestCover().colour)
        assertEquals(grey, savedColours()[cover.id])
        assertEquals(listOf(3L, vm.newest().id), vm.symbols.value.map { it.id }, "the pasted Symbol shows once")
        assertEquals(setOf(cover.id), vm.editSelection.value?.coverIds)
        assertEquals(setOf(vm.newest().id), vm.editSelection.value?.ids)
        vm.undo()
        settle()
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
        assertEquals(listOf(1L), vm.covers.value.map { it.id })
        assertFalse(vm.canUndo.value, "the paste was one step")
        vm.redo()
        settle()
        assertEquals(2, vm.symbols.value.size)
        assertEquals(grey, vm.newestCover().colour, "redo brings back the sampled colour")
        assertEquals(setOf(cover.id), vm.editSelection.value?.coverIds)
    }

    @Test fun aSampleThatFailsKeepsTheCopiedColour() = runTest {
        sampleFails = true
        val vm = seeded()
        vm.copied(box(30f, 30f, 110f, 110f))
        vm.pastedOn(1)
        settle()
        assertEquals(cream, vm.newestCover().colour)
        assertTrue(vm.canUndo.value)
    }

    @Test fun aSampleOverOneSecondKeepsTheCopiedColour() = runTest {
        sampleMillis = 5_000
        val vm = seeded()
        vm.copied(box(30f, 30f, 110f, 110f))
        vm.pastedOn(1)
        settle()
        settle()
        assertEquals(cream, vm.newestCover().colour)
        assertTrue(vm.canUndo.value)
    }

    @Test fun whileTheSampleRunsPasteUndoRedoDragAndDeleteDoNothing() = runTest {
        val vm = seeded()
        vm.copied(box(30f, 30f, 110f, 110f))
        vm.pastedOn(1)
        val symbol = vm.newest()
        val cover = vm.newestCover()
        vm.paste()
        assertEquals(2 to 2, vm.symbols.value.size to vm.covers.value.size, "paste")
        vm.undo()
        vm.redo()
        assertEquals(2 to 2, vm.symbols.value.size to vm.covers.value.size, "undo redo")
        vm.deleteSelection()
        assertEquals(2 to 2, vm.symbols.value.size to vm.covers.value.size, "delete")
        assertEquals(setOf(cover.id), vm.editSelection.value?.coverIds, "sel")
        vm.edit.penDown(1, Offset(symbol.x, symbol.y), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(symbol.x + 30f, symbol.y))
        vm.edit.penUp(Offset(symbol.x + 30f, symbol.y), moved = true, cancelled = false)
        assertEquals(2 to 2, vm.symbols.value.size to vm.covers.value.size, "drag1")
        vm.edit.penDown(1, Offset(45f, 45f), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(75f, 45f))
        vm.edit.penUp(Offset(75f, 45f), moved = true, cancelled = false)
        assertEquals(2, vm.symbols.value.size)
        assertEquals(2, vm.covers.value.size)
        assertEquals(Offset(symbol.x, symbol.y), Offset(vm.newest().x, vm.newest().y))
        assertEquals(cover.rect, vm.newestCover().rect)
        settle()
        assertEquals(2, vm.symbols.value.size)
        assertEquals(2, vm.covers.value.size)
        assertEquals(cover.rect, vm.newestCover().rect)
        assertEquals(grey, vm.newestCover().colour)
        vm.undo()
        settle()
        assertEquals(listOf(1L), vm.covers.value.map { it.id })
        assertFalse(vm.canUndo.value, "only the paste was a step")
    }

    @Test fun thePasteStepCountsOnlyOnceTheStepIsRecorded() = runTest {
        val vm = seeded()
        vm.copied(box(30f, 30f, 110f, 110f))
        vm.pastedOn(0)
        assertEquals(52f, vm.newestCover().left)
        vm.paste()
        settle()
        assertEquals(2, vm.covers.value.size, "a paste while the sample runs is refused")
        vm.paste()
        assertEquals(64f, vm.newestCover().left)
        settle()
        vm.undo()
        settle()
        vm.paste()
        assertEquals(64f, vm.newestCover().left, "an undone paste doesn't count")
    }

    @Test fun aPastedCoverErasesNoSymbolItLandsOn() = runTest {
        symbolDao.coverRows += CoverRow(1, sheetId, 0, 40f, 40f, 60f, 60f, cream)
        symbolDao.rows += fingering(3, 62f, 62f)
        val vm = viewModel()
        vm.copied(box(35f, 35f, 61f, 61f))
        assertEquals(emptySet(), vm.editSelection.value?.ids)
        vm.pastedOn(0)
        assertEquals(Rect(52f, 52f, 72f, 72f), vm.newestCover().rect)
        settle()
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
        assertEquals(listOf(3L), symbolDao.rows.map { it.id })
        vm.undo()
        settle()
        vm.redo()
        settle()
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
    }

    @Test fun aPasteBeforeTheSavedCoversLoadShowsEachCoverOnce() = runTest {
        symbolDao.readAfterMillis = 5_000
        symbolDao.coverRows += CoverRow(1, sheetId, 0, 150f, 150f, 180f, 180f, cream)
        val vm = viewModel()
        vm.pickTool(Tool.Cover)
        vm.edit.penDown(0, Offset(40f, 40f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(100f, 100f))
        vm.edit.penUp(Offset(100f, 100f), moved = true, cancelled = false)
        settle()
        val drawn = vm.editSelection.value?.coverIds
        assertEquals(1, drawn?.size)
        vm.copySelection()
        vm.pastedOn(1)
        settle()
        assertEquals(2, vm.covers.value.size, "the saved Cover is not loaded yet")
        advanceTimeBy(12_000)
        runCurrent()
        assertEquals(3, vm.covers.value.size)
        assertEquals(vm.covers.value.map { it.id }.distinct(), vm.covers.value.map { it.id })
    }
}
