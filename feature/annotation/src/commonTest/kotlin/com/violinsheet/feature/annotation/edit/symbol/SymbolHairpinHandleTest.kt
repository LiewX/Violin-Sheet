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

/**
 * A selected hairpin's end dots (#17 part 3): an end drag moves that end sideways, past the other end it inverts the
 * hairpin in the same undo step, it never comes within 1 staff space (5 pt here) of the other end, and it stops at the
 * Page edge (#33).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolHairpinHandleTest {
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

    /** Edit mode, Symbol tool on the Crescendo, Page 0 on screen, a crescendo [from] → [to] placed and selected. */
    private fun TestScope.withCrescendo(from: Offset = Offset(100f, 100f), to: Offset = Offset(130f, 100f)): AnnotationViewModel {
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
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Hairpin, kind = SymbolKind.HairpinCrescendo))
        vm.drag(from, to)
        settle()
        return vm
    }

    private fun AnnotationViewModel.drag(from: Offset, to: Offset, hit: FrameHit = FrameHit.Outside) {
        edit.penDown(0, from, pageSize, reach, hit)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = false)
    }

    private fun AnnotationViewModel.handle(h: SlurHandle, from: Offset, to: Offset) = drag(from, to, FrameHit.Corner(h.ordinal))

    private fun AnnotationViewModel.hairpin(): Symbol = symbols.value.single()

    private fun near(expected: Float, actual: Float?, what: String = "", within: Float = 1e-3f) =
        assertTrue(actual != null && abs(expected - actual) < within, "$what expected $expected, got $actual")

    private fun AnnotationViewModel.assertKind(kind: SymbolKind) = assertEquals(kind.stored, hairpin().kind)

    @Test fun aHairpinAloneHasTwoEndDotsAndNoCorners() = runTest {
        val vm = withCrescendo()
        val selected = assertNotNull(vm.symbolSelection.value)
        val ends = assertNotNull(selected.ends)
        assertEquals(vm.hairpin(), ends.symbol)
        assertEquals(listOf(SlurHandle.Start, SlurHandle.End), ends.shape.handles)
        assertFalse(selected.resizable)
    }

    @Test fun theEndDotMovesOnlyTheEndsXAsOneStep() = runTest {
        val vm = withCrescendo()
        vm.handle(SlurHandle.End, Offset(130f, 100f), Offset(140f, 120f))
        settle()
        val h = vm.hairpin()
        assertEquals(Offset(100f, 100f), Offset(h.x, h.y))
        near(140f, h.endX)
        near(100f, h.endY, "the pen's y doesn't count")
        vm.assertKind(SymbolKind.HairpinCrescendo)
        assertNull(h.bend)
        near(140f, symbolDao.rows.single().endX)
        vm.undo()
        near(130f, vm.hairpin().endX)
        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "the placement was the step before")
    }

    @Test fun aShortHairpinsEndDotAwayFromItsEndMovesTheEndByThePensMovement() = runTest {
        // 1 staff space long: its End dot is drawn at x 114.5 at 1 px per pt (Q16), 9.5 pt beyond the end.
        val vm = withCrescendo(to = Offset(105f, 100f))
        vm.edit.penDown(0, Offset(114.5f, 100f), pageSize, reach, FrameHit.Corner(SlurHandle.End.ordinal))
        vm.edit.dragTo(Offset(115.5f, 100f))
        near(106f, vm.symbolSelection.value?.reshaped?.endX, "1 pt of pen: no jump to the pen")
        vm.edit.dragTo(Offset(121.5f, 100f))
        vm.edit.penUp(Offset(121.5f, 100f), moved = true, cancelled = false)
        settle()
        near(112f, vm.hairpin().endX, "+7 pt")
        near(100f, vm.hairpin().x)
        vm.undo()
        near(105f, vm.hairpin().endX)
        vm.undo()
    }

    @Test fun theEndDraggedPastTheStartInvertsItInTheSameStep() = runTest {
        val vm = withCrescendo()
        vm.handle(SlurHandle.End, Offset(130f, 100f), Offset(80f, 100f))
        settle()
        val h = vm.hairpin()
        near(100f, h.x)
        near(80f, h.endX)
        vm.assertKind(SymbolKind.HairpinDecrescendo)
        assertEquals("hairpin.decrescendo", symbolDao.rows.single().kind)
        val shape = HairpinShape.of(h, 5f)
        assertEquals(Offset(100f, 100f), shape.tip, "the tip stays at the start dot")
        near(80f, shape.openTop.x, "the open end stays with the end dot")
        vm.undo()
        near(130f, vm.hairpin().endX)
        vm.assertKind(SymbolKind.HairpinCrescendo)
        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "one step undid both the move and the inversion")
    }

    @Test fun theEndSkipsTheZoneWithinOneStaffSpaceOfTheOtherEnd() = runTest {
        val vm = withCrescendo()
        vm.handle(SlurHandle.End, Offset(130f, 100f), Offset(97f, 100f))
        near(95f, vm.hairpin().endX, "3 pt left of the start: 1 sp left")
        vm.assertKind(SymbolKind.HairpinDecrescendo)
        vm.undo()
        vm.handle(SlurHandle.End, Offset(130f, 100f), Offset(103f, 100f))
        near(105f, vm.hairpin().endX, "3 pt right of the start: 1 sp right")
        vm.assertKind(SymbolKind.HairpinCrescendo)
        vm.undo()
        vm.handle(SlurHandle.End, Offset(130f, 100f), Offset(100f, 100f))
        near(105f, vm.hairpin().endX, "right on the start: the side it was on")
        vm.assertKind(SymbolKind.HairpinCrescendo)
    }

    @Test fun theStartDotDraggedPastTheEndInvertsIt() = runTest {
        val vm = withCrescendo()
        vm.handle(SlurHandle.Start, Offset(100f, 100f), Offset(140f, 100f))
        val h = vm.hairpin()
        near(140f, h.x)
        near(130f, h.endX)
        vm.assertKind(SymbolKind.HairpinDecrescendo)
        assertEquals(Offset(140f, 100f), HairpinShape.of(h, 5f).tip, "the tip stays at the start dot")
    }

    @Test fun theEndStopsOnceTheOpeningReachesTheTop() = runTest {
        // 20 pt long at y 3: the box top 0.603. The top reaches 0 where the opening is 5.2 pt: 47.12 pt long.
        val vm = withCrescendo(Offset(40f, 3f), Offset(60f, 3f))
        vm.handle(SlurHandle.End, Offset(60f, 3f), Offset(190f, 3f))
        val h = vm.hairpin()
        near(87.12f, h.endX, within = 0.01f)
        assertTrue(boxOf(h, 5f).top >= -0.01f, "box top ${boxOf(h, 5f).top}")
        near(3f, h.y)
        near(40f, h.x)
    }

    @Test fun theEndStopsAtTheSideEdge() = runTest {
        val vm = withCrescendo()
        vm.handle(SlurHandle.End, Offset(130f, 100f), Offset(250f, 100f))
        near(199.6f, vm.hairpin().endX, "box right at 200", within = 0.01f)
    }

    @Test fun aStillPenOnADotIsNoStep() = runTest {
        val vm = withCrescendo()
        val before = vm.hairpin()
        vm.edit.penDown(0, Offset(130f, 100f), pageSize, reach, FrameHit.Corner(SlurHandle.End.ordinal))
        vm.edit.penUp(Offset(130f, 100f), moved = false, cancelled = false)
        assertEquals(before, vm.hairpin())
        assertNull(vm.symbolSelection.value?.reshaped)
        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "only the placement was a step")
    }

    @Test fun aDirectionCornerOnAHairpinIsNoReshape() = runTest {
        // The pen layer never sends it (no direction dot); should it come, the hairpin moves as from inside its frame.
        val vm = withCrescendo()
        vm.drag(Offset(115f, 100f), Offset(125f, 110f), FrameHit.Corner(SlurHandle.Direction.ordinal))
        val h = vm.hairpin()
        near(110f, h.x)
        near(140f, h.endX)
        near(110f, h.y)
        vm.assertKind(SymbolKind.HairpinCrescendo)
    }

    @Test fun invertedSwapsOnlyTheHairpins() {
        assertEquals(SymbolKind.HairpinDecrescendo, SymbolKind.HairpinCrescendo.inverted)
        assertEquals(SymbolKind.HairpinCrescendo, SymbolKind.HairpinDecrescendo.inverted)
        assertEquals(SymbolKind.Slur, SymbolKind.Slur.inverted)
        assertEquals(SymbolKind.Fingering1, SymbolKind.Fingering1.inverted)
    }
}
