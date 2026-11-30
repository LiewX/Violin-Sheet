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
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.edit.Mode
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Slurs (#16 part 2): drag placement with the default arch, moves carrying both endpoints, thickness from the scale. */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolSlurTest {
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
    private var nextId = 100L
    private val pageSize = Size(200f, 300f)
    private val reach = 2f

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    /** A loaded ViewModel in Edit mode with the Symbol tool and the Slur chosen, Page 0 on screen. */
    private fun TestScope.editing(): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    7L, InkRepository(NoInk(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(NoSettings(), backgroundScope), EraserMemory(),
                    noScales(backgroundScope), NO_STAFF,
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.setMode(Mode.Edit)
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Slur, kind = SymbolKind.Slur))
        return vm
    }

    private fun AnnotationViewModel.drag(from: Offset, to: Offset, hit: FrameHit = FrameHit.Outside) {
        edit.penDown(0, from, pageSize, reach, hit)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = false)
    }

    private fun AnnotationViewModel.only(): Symbol = symbols.value.single()

    private fun near(expected: Float, actual: Float?, what: String = "") =
        assertTrue(actual != null && abs(expected - actual) < 1e-3f, "$what expected $expected, got $actual")

    @Test fun aDragPlacesASlurFromTheDownPointToTheLiftArchedAboveSelectedAndSaved() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(80f, 100f))
        settle()
        val s = vm.only()
        assertEquals("slur", s.kind)
        assertEquals(Offset(40f, 100f), Offset(s.x, s.y))
        near(80f, s.endX, "endX")
        near(100f, s.endY, "endY")
        // Only the direction is stored: +1, above.
        near(1f, s.bend, "bend")
        assertEquals(s.id, vm.symbolSelection.value?.ids?.single())
        val row = symbolDao.rows.single()
        assertEquals("slur", row.kind)
        near(80f, row.endX)
        near(100f, row.endY)
        near(1f, row.bend)
    }

    @Test fun thePlacementIsOneUndoStep() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(80f, 100f))
        settle()
        vm.undo()
        settle()
        assertTrue(vm.symbols.value.isEmpty())
        assertTrue(symbolDao.rows.isEmpty())
        assertFalse(vm.canUndo.value)
    }

    @Test fun theSlurShowsUnderThePenWhileDragging() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(70f, 90f))
        val shown = assertNotNull(vm.symbolPlacing.value)
        assertEquals(Offset(40f, 100f), Offset(shown.x, shown.y))
        near(70f, shown.endX)
        near(100f, shown.endY, "at the start's height: the pen's y doesn't count")
        near(1f, shown.bend)
        assertTrue(vm.symbols.value.isEmpty())
    }

    @Test fun aDragEndingLowerPlacesAHorizontalSlur() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(80f, 160f))
        val s = vm.only()
        near(80f, s.endX)
        near(100f, s.endY)
        near(1f, s.bend)
    }

    @Test fun aDragStraightDownIsNoSlurButAFirstTap() = runTest {
        // Along x it never left the start: the zero-length rule measures along x.
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(40.5f, 160f))
        assertTrue(vm.symbols.value.isEmpty())
        assertNotNull(vm.slurStart.value, "the start is pending")
    }

    @Test fun anEndPastThePageEdgeStaysOnThePage() = runTest {
        val vm = editing()
        vm.drag(Offset(150f, 280f), Offset(260f, 340f))
        val s = vm.only()
        // The end clamps to x 200; the whole slur then moves left by half the middle thickness (0.55 pt) (#33).
        near(149.45f, s.x)
        near(199.45f, s.endX)
        near(280f, s.endY, "at the start's height")
    }

    @Test fun aSlurPlacedAtTheTopIsPushedDownByItsArch() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 1f), Offset(80f, 1f))
        val s = vm.only()
        // L 40: arch h = 2·(2/π)·atan(π·40/80)·5 = 6.39, plus half the middle thickness 0.55 → y 6.94 (#33).
        near(6.94f, s.y, "y")
        near(6.94f, s.endY, "endY")
        near(40f, s.x)
        near(80f, s.endX)
    }

    @Test fun aPendingStartAtTheTopKeepsTheTappedPoint() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 0.2f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(40f, 0.2f), moved = false, cancelled = false)
        assertEquals(Offset(40f, 0.2f), vm.slurStart.value?.point)
    }

    @Test fun aTapPlacesNoSlur() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(40f, 100f), moved = false, cancelled = false)
        assertTrue(vm.symbols.value.isEmpty())
        assertNull(vm.symbolPlacing.value)
        assertFalse(vm.canUndo.value)
    }

    @Test fun aDragBackToItsStartPlacesNothing() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(80f, 100f))
        vm.edit.dragTo(Offset(40.5f, 100f))
        vm.edit.penUp(Offset(40.5f, 100f), moved = true, cancelled = false)
        assertTrue(vm.symbols.value.isEmpty())
        assertFalse(vm.canUndo.value)
    }

    @Test fun aLostLiftPlacesToTheLastPointOnThePage() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(90f, 110f))
        // The pen layer's abandon(): penUp at lastOnPage with moved = true.
        vm.edit.penUp(Offset(90f, 110f), moved = true, cancelled = false)
        near(90f, vm.only().endX)
        near(100f, vm.only().endY)
    }

    @Test fun aLostLiftThatNeverLeftTheSlopPlacesNothing() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(40f, 100f), moved = true, cancelled = false)
        assertTrue(vm.symbols.value.isEmpty())
    }

    @Test fun aCancelledDragPlacesNothing() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(90f, 110f))
        vm.edit.penUp(Offset(90f, 110f), moved = true, cancelled = true)
        assertTrue(vm.symbols.value.isEmpty())
    }

    @Test fun aMoveCarriesBothEndpointsAndKeepsTheBend() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(80f, 100f))
        vm.edit.clearSelection()
        // The start is on the curve, so the pen catches it.
        vm.drag(Offset(40f, 100f), Offset(50f, 120f))
        settle()
        val s = vm.only()
        assertEquals(Offset(50f, 120f), Offset(s.x, s.y))
        near(90f, s.endX)
        near(120f, s.endY)
        near(1f, s.bend)
        near(90f, symbolDao.rows.single().endX)
        vm.undo()
        near(80f, vm.only().endX)
        near(100f, vm.only().endY)
    }

    @Test fun aSelectedSlurHasNoCornerResizeCornerZeroIsItsStartDot() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(80f, 100f))
        assertFalse(assertNotNull(vm.symbolSelection.value).resizable)
        vm.drag(Offset(40f, 100f), Offset(30f, 100f), hit = FrameHit.Corner(0))
        val s = vm.only()
        assertEquals(Offset(30f, 100f), Offset(s.x, s.y))
        near(80f, s.endX)
        near(1f, s.bend)
        assertEquals(1f, s.scale)
    }

    @Test fun aGlyphSelectionStaysResizable() = runTest {
        val vm = editing()
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Fingering, kind = SymbolKind.Fingering1))
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(40f, 100f), moved = false, cancelled = false)
        assertTrue(assertNotNull(vm.symbolSelection.value).resizable)
    }

    @Test fun aSymbolScaleChangeThickensAndRaisesItAndKeepsTheEndpoints() = runTest {
        val vm = editing()
        vm.setPageSpaces(mapOf(0 to 5f))
        vm.drag(Offset(40f, 100f), Offset(80f, 100f))
        val before = vm.only()
        val thinHeight = assertNotNull(vm.symbolSelection.value).frame.halfSize.height
        vm.setPageSpaces(mapOf(0 to 10f))
        assertEquals(before, vm.only())
        // The frame is the arch height plus the middle thickness high. At 5 pt per space the 40 pt chord is 8 spaces:
        // 1.2782 sp = 6.3909 pt, thickness 1.1 pt; at 10 pt it is 4 spaces: 0.8477 sp = 8.4769 pt, thickness 2.2 pt.
        near(thinHeight + (8.4769f - 6.3909f + 1.1f) / 2, assertNotNull(vm.symbolSelection.value).frame.halfSize.height, "half height")
    }

    @Test fun aSavedSlurLoadsWithItsEndpointsAndBend() = runTest {
        symbolDao.rows += com.violinsheet.core.data.symbol.SymbolRow(10, 7L, 0, "slur", 40f, 100f, 1f, 0xFF000000.toInt(), 80f, 100f, -5f)
        val vm = editing()
        val s = vm.only()
        near(80f, s.endX)
        near(-5f, s.bend)
    }
}
