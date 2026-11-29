package com.violinsheet.feature.annotation.edit.symbol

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
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolScaleRepository
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.edit.Mode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Symbol sizes follow each Page's Symbol scale (its staff space × the Sheet's factor): drawing boxes, the selection
 * frame, hit test, erase, lasso, placement and drag. Fingering 1's glyph box is 0.468 × 1.016 staff spaces (Bravura).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolSizingTest {
    private class NoInk : InkDao {
        override suspend fun forSheet(sheetId: Long) = emptyList<InkStrokeRow>()
        override suspend fun insert(rows: List<InkStrokeRow>) = Unit
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) = emptyList<Long>()
    }

    private class NoSettings : SettingDao {
        override fun observe(key: String) = flowOf<String?>(null)
        override suspend fun upsert(value: SettingValue) = Unit
        override suspend fun delete(key: String) = Unit
    }

    private val symbolDao = FakeSymbolDao()
    private val scaleDao = FakeSymbolScaleDao()
    private var nextId = 100L
    private val pageSize = Size(200f, 300f)
    private val reach = 0.5f

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    /** A loaded ViewModel in Edit mode with the Symbol tool, Pages 0 and 1 on screen. */
    private fun TestScope.editing(): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    7L, InkRepository(NoInk(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(NoSettings(), backgroundScope), EraserMemory(),
                    SymbolScaleRepository(scaleDao, backgroundScope), NO_STAFF,
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.setMode(Mode.Edit)
        return vm
    }

    private fun AnnotationViewModel.tap(at: Offset, page: Int = 0) {
        edit.penDown(page, at, pageSize, reach, FrameHit.Outside)
        edit.penUp(at, moved = false, cancelled = false)
    }

    private fun AnnotationViewModel.frameHalf(): Size = assertNotNull(symbolSelection.value).frame.halfSize

    private fun near(expected: Float, actual: Float) = assertTrue(abs(expected - actual) < 1e-3f, "expected $expected, got $actual")

    private fun near(expected: Size, actual: Size) {
        near(expected.width, actual.width)
        near(expected.height, actual.height)
    }

    @Test fun withNoSpacesKnownASymbolHasTheStandardFivePointBox() = runTest {
        val vm = editing()
        vm.tap(Offset(50f, 60f))
        near(Size(1.17f, 2.54f), vm.frameHalf())
    }

    @Test fun onAPageWithASevenPointSpaceTheBoxIsSevenFifthsAndOtherPagesKeepTheStandard() = runTest {
        val vm = editing()
        vm.setPageSpaces(mapOf(0 to 7f))
        vm.tap(Offset(50f, 60f))
        near(Size(1.638f, 3.556f), vm.frameHalf())
        vm.tap(Offset(50f, 60f), page = 1)
        near(Size(1.17f, 2.54f), vm.frameHalf())
    }

    @Test fun aSheetScaleResizesEverySymbolAndTheLiveSelectionFrameFollows() = runTest {
        val vm = editing()
        vm.setPageSpaces(mapOf(0 to 5f))
        vm.tap(Offset(50f, 60f))
        vm.tap(Offset(100f, 60f))
        vm.edit.loopDone(0, listOf(Offset(0f, 0f), Offset(200f, 0f), Offset(200f, 200f), Offset(0f, 200f)))
        assertEquals(2, vm.symbolSelection.value?.ids?.size)
        vm.setSheetScale(1.5f)
        // Two boxes of 0.468 × 1.016 spaces of 7.5 pt, 50 pt apart: half width (50 + 3.51) / 2, half height 3.81.
        near(Size(26.755f, 3.81f), vm.frameHalf())
        near(75f, assertNotNull(vm.symbolSelection.value).frame.center.x)
        // The stored Symbols don't change: only the factor does.
        assertTrue(vm.symbols.value.all { it.scale == 1f })
    }

    @Test fun nonPositiveSpacesAndScalesAreIgnored() = runTest {
        val vm = editing()
        vm.setPageSpaces(mapOf(0 to 0f, 1 to -3f))
        vm.setSheetScale(0f)
        vm.setSheetScale(-1f)
        vm.tap(Offset(50f, 60f))
        near(Size(1.17f, 2.54f), vm.frameHalf())
        assertEquals(emptyMap(), vm.pageSpaces.value)
        assertEquals(1f, vm.sheetScale.value)
    }

    @Test fun aPageSpaceChangeResizesThePlacedSymbolsSelection() = runTest {
        val vm = editing()
        vm.tap(Offset(50f, 60f))
        vm.setPageSpaces(mapOf(0 to 7f))
        near(Size(1.638f, 3.556f), vm.frameHalf())
    }

    @Test fun theHitTestUsesTheScaledBox() = runTest {
        val vm = editing()
        vm.tap(Offset(50f, 60f))
        vm.edit.clearSelection()
        vm.setPageSpaces(mapOf(0 to 7f))
        // 3.3 pt below the centre: outside the 5 pt box (2.54 + reach 0.5), inside the 7 pt one (3.556).
        vm.tap(Offset(50f, 63.3f))
        assertEquals(1, vm.symbols.value.size)
        assertEquals(vm.symbols.value.single().id, vm.symbolSelection.value?.ids?.single())
    }

    @Test fun theStandardBoxMissesTheSameTapAndPlacesAnother() = runTest {
        val vm = editing()
        vm.tap(Offset(50f, 60f))
        vm.edit.clearSelection()
        vm.tap(Offset(50f, 63.3f))
        assertEquals(2, vm.symbols.value.size)
    }

    @Test fun theEraserUsesTheScaledBox() = runTest {
        val vm = editing()
        vm.tap(Offset(50f, 60f))
        settle()
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(50f, 63.3f), reach)
        vm.edit.endErase(cancelled = false)
        assertEquals(1, vm.symbols.value.size)
        vm.setPageSpaces(mapOf(0 to 7f))
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(50f, 63.3f), reach)
        vm.edit.endErase(cancelled = false)
        assertTrue(vm.symbols.value.isEmpty())
    }

    @Test fun theLassoUsesTheScaledBox() = runTest {
        val vm = editing()
        vm.tap(Offset(50f, 60f))
        // A loop 1.5 × 3 pt around the centre holds the 5 pt box (1.17 × 2.54), not a 7 pt one (1.638 × 3.556).
        val loop = listOf(Offset(48.5f, 57f), Offset(51.5f, 57f), Offset(51.5f, 63f), Offset(48.5f, 63f))
        vm.edit.loopDone(0, loop)
        assertNotNull(vm.symbolSelection.value)
        vm.setPageSpaces(mapOf(0 to 7f))
        vm.edit.loopDone(0, loop)
        assertNull(vm.symbolSelection.value)
    }

    @Test fun placementKeepsTheScaledBoxInsideThePage() = runTest {
        val vm = editing()
        vm.setPageSpaces(mapOf(0 to 7f))
        vm.tap(Offset(199.5f, 0.5f))
        val s = vm.symbols.value.single()
        near(200f - 1.638f, s.x)
        near(3.556f, s.y)
    }

    @Test fun aMoveStopsTheScaledBoxAtThePageEdge() = runTest {
        val vm = editing()
        vm.setPageSpaces(mapOf(0 to 7f))
        vm.tap(Offset(50f, 60f))
        vm.edit.penDown(0, Offset(50f, 60f), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(400f, 60f))
        vm.edit.penUp(Offset(400f, 60f), moved = true, cancelled = false)
        near(200f - 1.638f, vm.symbols.value.single().x)
    }

    @Test fun aSpaceChangeDuringADragWaitsForTheLiftThenTheFrameFollows() = runTest {
        val vm = editing()
        vm.tap(Offset(50f, 60f))
        vm.edit.penDown(0, Offset(50f, 60f), pageSize, reach, FrameHit.Inside)
        vm.setPageSpaces(mapOf(0 to 7f))
        near(Size(1.17f, 2.54f), vm.frameHalf())
        vm.edit.penUp(Offset(50f, 60f), moved = false, cancelled = false)
        near(Size(1.638f, 3.556f), vm.frameHalf())
    }

    @Test fun theStoredScaleLoadsAtOpen() = runTest {
        scaleDao.scale = 1.5f
        val vm = editing()
        assertEquals(1.5f, vm.sheetScale.value)
    }

    @Test fun aSliderMoveBeforeTheStoredScaleLoadsIsKept() = runTest {
        scaleDao.scale = 1.5f
        val gate = CompletableDeferred<Unit>().also { scaleDao.scaleGate = it }
        val vm = editing()
        vm.setSheetScale(0.8f)
        vm.saveSheetScale()
        gate.complete(Unit)
        settle()
        assertEquals(0.8f, vm.sheetScale.value)
        assertEquals(0.8f, scaleDao.scale)
    }

    @Test fun theSliderResizesLiveAndSavesOnlyOnRelease() = runTest {
        val vm = editing()
        vm.setSheetScale(1.5f)
        settle()
        assertNull(scaleDao.scale)
        vm.saveSheetScale()
        settle()
        assertEquals(1.5f, scaleDao.scale)
        vm.setSheetScale(1f)
        vm.saveSheetScale()
        settle()
        assertNull(scaleDao.scale)
    }

    @Test fun aScaleChangeIsNotAnUndoStep() = runTest {
        val vm = editing()
        assertEquals(false, vm.canUndo.value)
        vm.setSheetScale(2f)
        vm.saveSheetScale()
        settle()
        assertEquals(false, vm.canUndo.value)
        vm.tap(Offset(50f, 60f))
        vm.setSheetScale(1.5f)
        vm.saveSheetScale()
        vm.undo()
        settle()
        // Undo removes the placed Symbol; the factor stays.
        assertEquals(emptyList(), vm.symbols.value)
        assertEquals(1.5f, vm.sheetScale.value)
        assertEquals(1.5f, scaleDao.scale)
        assertEquals(false, vm.canUndo.value)
    }
}
