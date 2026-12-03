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
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.edit.EditTool
import com.violinsheet.feature.annotation.edit.Mode
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.STANDARD_STAFF_SPACE
import com.violinsheet.feature.annotation.edit.symbol.boxOf
import com.violinsheet.feature.annotation.edit.symbol.noScales
import kotlinx.coroutines.CancellationException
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CoverEraseTest {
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
    private val black = 0xFF000000.toInt()

    private var sampleMillis = 0L
    private var sampleError: Exception? = null

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        store: ViewModelStore = ViewModelStore(),
        repository: SymbolRepository = SymbolRepository(symbolDao, backgroundScope),
    ): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(FakeInkDao(), backgroundScope), repository,
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                    samplePaper = { _, _, _ ->
                        delay(sampleMillis)
                        sampleError?.let { throw it }
                        cream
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

    private fun TestScope.covering(
        store: ViewModelStore = ViewModelStore(),
        repository: SymbolRepository = SymbolRepository(symbolDao, backgroundScope),
    ): AnnotationViewModel {
        val vm = viewModel(store, repository)
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.setMode(Mode.Edit)
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Cover))
        return vm
    }

    private fun AnnotationViewModel.drag(from: Offset, to: Offset, cancelled: Boolean = false) {
        edit.penDown(0, from, pageSize, reach, FrameHit.Outside)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = cancelled)
    }

    private fun seed(symbol: Symbol) {
        symbolDao.rows += SymbolRow(
            symbol.id, sheetId, symbol.pageIndex, symbol.kind, symbol.x, symbol.y, symbol.scale, symbol.colour,
            symbol.endX, symbol.endY, symbol.bend,
        )
    }

    private fun glyph(id: Long, kind: String = "fingering.1", x: Float = 50f, y: Float = 60f, page: Int = 0) =
        Symbol(id, page, kind, x, y, colour = black)

    private val slur = Symbol(2, 0, "slur", 40f, 100f, colour = black, endX = 80f, endY = 100f, bend = 1f)

    private val hairpin = Symbol(3, 0, "hairpin.crescendo", 100f, 150f, colour = black, endX = 140f, endY = 150f)

    private fun ids(vm: AnnotationViewModel) = vm.symbols.value.map { it.id }

    private fun savedIds() = symbolDao.rows.map { it.id }

    private val space = { _: Int -> STANDARD_STAFF_SPACE }

    @Test fun aGlyphShowsFadedWhileTheRectangleTouchesItAndDraggingOffBringsItBack() = runTest {
        seed(glyph(1))
        val vm = covering()
        vm.edit.penDown(0, Offset(40f, 40f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(45f, 45f))
        assertEquals(emptySet(), vm.fadedSymbols.value)
        vm.edit.dragTo(Offset(55f, 65f))
        assertEquals(setOf(1L), vm.fadedSymbols.value)
        vm.edit.dragTo(Offset(45f, 45f))
        assertEquals(emptySet(), vm.fadedSymbols.value, "dragged off: back")
        assertEquals(listOf(1L), ids(vm), "only faded, never out of the list while dragging")
        vm.edit.dragTo(Offset(55f, 65f))
        vm.edit.penUp(Offset(55f, 65f), moved = true, cancelled = false)
        assertEquals(emptySet(), vm.fadedSymbols.value)
        assertTrue(ids(vm).isEmpty(), "gone at the lift")
        settle()
        assertTrue(savedIds().isEmpty())
        assertEquals(1, symbolDao.coverRows.size)
    }

    @Test fun oneUndoBringsTheSymbolsBackAndRemovesTheCoverAndRedoErasesAgain() = runTest {
        seed(glyph(1))
        val vm = covering()
        vm.drag(Offset(40f, 40f), Offset(55f, 65f))
        settle()
        val cover = vm.covers.value.single()
        vm.undo()
        settle()
        assertEquals(listOf(1L), ids(vm))
        assertEquals(listOf(1L), savedIds())
        assertTrue(vm.covers.value.isEmpty())
        assertTrue(symbolDao.coverRows.isEmpty())
        assertFalse(vm.canUndo.value, "one step")
        vm.redo()
        settle()
        assertTrue(ids(vm).isEmpty())
        assertTrue(savedIds().isEmpty())
        assertEquals(listOf(cover), vm.covers.value)
        assertEquals(1, symbolDao.coverRows.size)
    }

    @Test fun aSlurGoesWhenTheRectangleCrossesItsArchAndStaysForTheSpaceUnderIt() = runTest {
        seed(slur)
        val vm = covering()
        vm.drag(Offset(55f, 96f), Offset(65f, 99f))
        assertEquals(listOf(2L), ids(vm), "only under the arch")
        settle()
        vm.drag(Offset(55f, 90f), Offset(65f, 95f))
        assertTrue(ids(vm).isEmpty())
        settle()
        assertTrue(savedIds().isEmpty())
    }

    @Test fun aHairpinGoesWhenTheRectangleCrossesALineAndStaysForTheWedge() = runTest {
        seed(hairpin)
        val vm = covering()
        vm.drag(Offset(125f, 149.5f), Offset(135f, 150.5f))
        assertEquals(listOf(3L), ids(vm), "only inside the wedge")
        settle()
        vm.drag(Offset(125f, 145f), Offset(135f, 149f))
        assertTrue(ids(vm).isEmpty())
    }

    @Test fun symbolsOfEveryGroupGoButNotOnAnotherPage() = runTest {
        seed(glyph(1, "articulation.accent", 30f, 30f))
        seed(glyph(4, "dynamic.mf", 40f, 40f))
        seed(glyph(5, "bowing.up", 50f, 50f))
        seed(glyph(6, "fingering.2", 40f, 40f, page = 1))
        val vm = covering()
        vm.drag(Offset(25f, 25f), Offset(55f, 55f))
        assertEquals(listOf(6L), ids(vm))
        settle()
        assertEquals(listOf(6L), savedIds())
    }

    @Test fun aSymbolPushedInsideItsPageIsTouchedWhereItIsDrawn() = runTest {
        val edge = glyph(1, x = 199.5f)
        assertTrue(boxOf(edge, space).left > 197.9f, "its stored box is clear of the rectangle")
        seed(edge)
        val vm = covering()
        vm.drag(Offset(196f, 55f), Offset(197.8f, 65f))
        assertTrue(ids(vm).isEmpty())
    }

    @Test fun aCancelledDragOrAToolSwitchRestoresTheFadedSymbols() = runTest {
        seed(glyph(1))
        val vm = covering()
        vm.drag(Offset(40f, 40f), Offset(55f, 65f), cancelled = true)
        assertEquals(emptySet(), vm.fadedSymbols.value)
        vm.edit.penDown(0, Offset(40f, 40f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(55f, 65f))
        assertEquals(setOf(1L), vm.fadedSymbols.value)
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Lasso))
        assertEquals(emptySet(), vm.fadedSymbols.value)
        vm.edit.penUp(Offset(55f, 65f), moved = true, cancelled = false)
        settle()
        assertEquals(listOf(1L), ids(vm))
        assertEquals(listOf(1L), savedIds())
        assertTrue(vm.covers.value.isEmpty())
        assertFalse(vm.canUndo.value)
    }

    @Test fun aTapErasesNothing() = runTest {
        seed(glyph(1))
        val vm = covering()
        vm.edit.penDown(0, Offset(50f, 60f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(50f, 60f), moved = false, cancelled = false)
        settle()
        assertEquals(listOf(1L), ids(vm))
        assertFalse(vm.canUndo.value)
    }

    @Test fun aSymbolPlacedOnACoverLaterStays() = runTest {
        val vm = covering()
        vm.drag(Offset(20f, 20f), Offset(80f, 80f))
        settle()
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Symbol))
        vm.edit.penDown(0, Offset(50f, 50f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(50f, 50f), moved = false, cancelled = false)
        settle()
        assertEquals(1, vm.symbols.value.size)
        assertEquals(1, symbolDao.rows.size)
        assertEquals(1, vm.covers.value.size)
    }

    @Test fun closingTheSheetWhileSamplingStillSavesTheStep() = runTest {
        sampleMillis = 500
        seed(glyph(1))
        val store = ViewModelStore()
        val vm = covering(store)
        vm.drag(Offset(40f, 40f), Offset(55f, 65f))
        runCurrent()
        store.clear()
        settle()
        assertEquals(cream, symbolDao.coverRows.single().colour)
        assertTrue(savedIds().isEmpty())
    }

    @Test fun closingTheSheetWhileASamplingTimesOutSavesItWhite() = runTest {
        sampleMillis = 5_000
        val store = ViewModelStore()
        val vm = covering(store)
        vm.drag(Offset(40f, 40f), Offset(55f, 65f))
        runCurrent()
        store.clear()
        settle()
        assertEquals(PAPER_WHITE, symbolDao.coverRows.single().colour)
    }

    @Test fun aRenderCancelledByAClosedDocumentGivesWhite() = runTest {
        sampleError = CancellationException("document closed")
        val vm = covering()
        vm.drag(Offset(40f, 40f), Offset(55f, 65f))
        settle()
        assertEquals(PAPER_WHITE, vm.covers.value.single().colour)
        assertEquals(PAPER_WHITE, symbolDao.coverRows.single().colour)
        assertTrue(vm.canUndo.value)
    }

    @Test fun touchesRectFollowsTheEraserRule() {
        val box = boxOf(glyph(1), space)
        assertTrue(symbolTouchesRect(glyph(1), Rect(box.right, box.bottom, box.right + 5f, box.bottom + 5f), space), "a shared corner")
        assertFalse(symbolTouchesRect(glyph(1), Rect(box.right + 0.1f, box.top, box.right + 5f, box.bottom), space))
        assertTrue(symbolTouchesRect(slur, Rect(0f, 0f, 200f, 300f), space), "wholly inside")
        assertTrue(symbolTouchesRect(slur, Rect(38f, 98f, 42f, 102f), space), "its tip")
        assertFalse(symbolTouchesRect(slur, Rect(45f, 101f, 75f, 110f), space), "under the chord")
        assertTrue(symbolTouchesRect(hairpin, Rect(98f, 149f, 102f, 151f), space), "its tip")
        assertFalse(symbolTouchesRect(hairpin, Rect(141f, 140f, 150f, 160f), space), "past its open end")
    }

    @Test fun aLostLiftThatNeverMovedDrawsAndErasesNothing() = runTest {
        seed(glyph(1))
        val vm = covering()
        vm.edit.penDown(0, Offset(50f, 60f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(50f, 60f), moved = true, cancelled = false)
        settle()
        assertTrue(vm.covers.value.isEmpty())
        assertEquals(listOf(1L), ids(vm))
        assertEquals(listOf(1L), savedIds())
        assertTrue(symbolDao.coverRows.isEmpty())
        assertFalse(vm.canUndo.value)
    }

    @Test fun reopeningBeforeTheSampleEndsShowsTheNewCoverWithoutItsErasedSymbols() = runTest {
        seed(glyph(1))
        val store = ViewModelStore()
        val repository = SymbolRepository(symbolDao, backgroundScope)
        val vm = covering(store, repository)
        sampleMillis = 500
        vm.drag(Offset(40f, 40f), Offset(55f, 65f))
        runCurrent()
        store.clear()
        val reopened = viewModel(repository = repository)
        settle()
        assertEquals(symbolDao.coverRows.map { it.id }, reopened.covers.value.map { it.id })
        assertEquals(1, reopened.covers.value.size)
        assertTrue(ids(reopened).isEmpty())
        assertTrue(savedIds().isEmpty())
    }

    @Test fun reopeningAfterAFailedSampleStillLoads() = runTest {
        val store = ViewModelStore()
        val repository = SymbolRepository(symbolDao, backgroundScope)
        val vm = covering(store, repository)
        sampleError = IllegalStateException("render failed")
        vm.drag(Offset(40f, 40f), Offset(55f, 65f))
        store.clear()
        val reopened = viewModel(repository = repository)
        settle()
        assertEquals(1, reopened.covers.value.size)
    }
}
