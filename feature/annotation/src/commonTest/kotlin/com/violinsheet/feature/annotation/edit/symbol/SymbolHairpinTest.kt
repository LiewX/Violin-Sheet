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
import com.violinsheet.feature.annotation.edit.EditTool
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

/** Hairpins (#17 part 2): placing either way round, the opening, tap select in the wedge, eraser, lasso, move. */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolHairpinTest {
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

    /** Edit mode, Symbol tool on the Hairpin group with [kind] chosen, Page 0 on screen. */
    private fun TestScope.editing(kind: SymbolKind = SymbolKind.HairpinCrescendo): AnnotationViewModel {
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
        vm.choose(kind)
        return vm
    }

    private fun AnnotationViewModel.choose(kind: SymbolKind) = setEditTools(editTools.value.copy(group = kind.group, kind = kind))

    private fun AnnotationViewModel.tap(at: Offset) {
        edit.penDown(0, at, pageSize, reach, FrameHit.Outside)
        edit.penUp(at, moved = false, cancelled = false)
    }

    private fun AnnotationViewModel.drag(from: Offset, to: Offset, hit: FrameHit = FrameHit.Outside) {
        edit.penDown(0, from, pageSize, reach, hit)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = false)
    }

    /** A crescendo (100, 100) → (130, 100), 6 staff spaces, opening 4.653 pt: placed, then the selection cleared. */
    private fun TestScope.withCrescendo(): AnnotationViewModel {
        val vm = editing()
        vm.drag(Offset(100f, 100f), Offset(130f, 100f))
        settle()
        vm.edit.clearSelection()
        return vm
    }

    private fun AnnotationViewModel.hairpin(): Symbol = symbols.value.single { it.kind.startsWith("hairpin.") }

    private fun AnnotationViewModel.selectedId(): Long? = symbolSelection.value?.ids?.single()

    private fun near(expected: Float, actual: Float?, what: String = "") =
        assertTrue(actual != null && abs(expected - actual) < 1e-3f, "$what expected $expected, got $actual")

    @Test fun aCrescendoIsPlacedByADragAtTheStartsHeightAndUndone() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(70f, 105f))
        settle()
        val h = vm.hairpin()
        assertEquals("hairpin.crescendo", h.kind)
        assertEquals(Offset(40f, 100f), Offset(h.x, h.y))
        near(70f, h.endX)
        near(100f, h.endY, "the pen's y doesn't count")
        assertNull(h.bend)
        val row = symbolDao.rows.single()
        assertEquals("hairpin.crescendo", row.kind)
        near(70f, row.endX)
        assertNull(row.bend)
        val selection = assertNotNull(vm.symbolSelection.value)
        assertEquals(h.id, selection.ids.single())
        assertFalse(selection.resizable)
        vm.undo()
        settle()
        assertTrue(vm.symbols.value.isEmpty())
        assertTrue(symbolDao.rows.isEmpty())
    }

    @Test fun aDecrescendoByTwoTapsRightFirstKeepsThePensOrderAndItsTipOnTheRight() = runTest {
        val vm = editing(SymbolKind.HairpinDecrescendo)
        vm.tap(Offset(70f, 100f))
        assertTrue(vm.symbols.value.isEmpty(), "the first tap leaves a start")
        vm.tap(Offset(40f, 100f))
        settle()
        val h = vm.hairpin()
        assertEquals("hairpin.decrescendo", h.kind)
        near(70f, h.x)
        near(40f, h.endX)
        near(70f, HairpinShape.of(h, STANDARD_STAFF_SPACE).tip.x, "tip")
    }

    @Test fun undoAfterAFirstTapCancelsOnlyThatTapWithTheLastHairpinStillSelected() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(70f, 105f))
        settle()
        assertNotNull(vm.symbolSelection.value)
        vm.tap(Offset(40f, 200f))
        settle()
        assertNotNull(vm.slurStart.value)
        vm.undo()
        settle()
        assertNull(vm.slurStart.value, "the first tap is cancelled")
        assertEquals(1, vm.symbols.value.size, "the hairpin placed before it stays")
        assertEquals(1, symbolDao.rows.size)
        vm.undo()
        settle()
        assertTrue(vm.symbols.value.isEmpty(), "the next Undo undoes the hairpin")
    }

    @Test fun aShortDragIsOneStaffSpaceLongAndATinyOneIsATap() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(43f, 100f))
        settle()
        near(45f, vm.hairpin().endX, "1 staff space")
        vm.undo()
        settle()
        vm.drag(Offset(40f, 100f), Offset(41f, 100f))
        settle()
        assertTrue(vm.symbols.value.isEmpty(), "within the tap slop: nothing placed")
        assertEquals(Offset(40f, 100f), vm.slurStart.value?.point, "a pending start")
    }

    @Test fun aShortOneAtThePagesRightEdgeIsPushedInsideWhole() = runTest {
        val vm = editing()
        // The pen end is clamped to the Page (200), the 1 sp minimum puts the end at 200, the round cap 0.4 beyond.
        vm.drag(Offset(195f, 100f), Offset(199f, 100f))
        settle()
        val h = vm.hairpin()
        near(194.6f, h.x)
        near(199.6f, h.endX)
        assertTrue(boxOf(h, STANDARD_STAFF_SPACE).right <= 200f + FIT_TOLERANCE)
    }

    @Test fun anEndWithNoEndXDrawsAndCatchesNothingInside() {
        val bare = HairpinShape.of(Symbol(1, 0, SymbolKind.HairpinCrescendo.stored, 100f, 100f, 1f, 0), STANDARD_STAFF_SPACE)
        assertEquals(0f, bare.length)
        assertEquals(0f, bare.opening)
        assertFalse(bare.insideWedge(Offset(100f, 100f)))
    }

    @Test fun aTapInTheWedgeSelectsItForTheHairpinGroupAndTheLassoOnly() = runTest {
        val vm = withCrescendo()
        val id = vm.hairpin().id
        vm.tap(Offset(125f, 100f))
        assertEquals(id, vm.selectedId(), "Hairpin group")
        assertEquals(1, vm.symbols.value.size)
        vm.edit.clearSelection()
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Lasso))
        vm.tap(Offset(125f, 100f))
        assertEquals(id, vm.selectedId(), "Lasso")
        vm.edit.clearSelection()
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Symbol))
        vm.choose(SymbolKind.Fingering1)
        vm.tap(Offset(125f, 100f))
        settle()
        assertEquals(2, vm.symbols.value.size, "another group: the wedge is empty Page")
        val fingering = vm.symbols.value.single { it.kind == "fingering.1" }
        assertEquals(Offset(125f, 100f), Offset(fingering.x, fingering.y))
        vm.undo()
        settle()
        vm.edit.clearSelection()
        vm.choose(SymbolKind.HairpinCrescendo)
        vm.tap(Offset(110f, 95f))
        assertNull(vm.symbolSelection.value, "4.21 pt from the lines, outside the wedge")
        assertEquals(Offset(110f, 95f), vm.slurStart.value?.point)
    }

    @Test fun theEraserInTheWedgeLeavesItAndOnALineTakesIt() = runTest {
        val vm = withCrescendo()
        settle()
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(125f, 100f), 0.5f)
        vm.edit.endErase(cancelled = false)
        settle()
        assertEquals(1, vm.symbols.value.size, "in the wedge")
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(125f, 98.06f), 0.5f)
        vm.edit.endErase(cancelled = false)
        settle()
        assertTrue(vm.symbols.value.isEmpty(), "on the upper line")
        assertTrue(symbolDao.rows.isEmpty())
        vm.undo()
        settle()
        assertEquals(1, vm.symbols.value.size)
        assertEquals(1, symbolDao.rows.size)
    }

    @Test fun theLassoSelectsItOnlyWhenItsLinesAreWhollyInside() = runTest {
        val vm = withCrescendo()
        fun rect(l: Float, t: Float, r: Float, b: Float) = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))
        vm.edit.loopDone(0, rect(95f, 95f, 135f, 105f))
        assertEquals(vm.hairpin().id, vm.selectedId())
        vm.edit.clearSelection()
        vm.edit.loopDone(0, rect(95f, 95f, 128f, 105f))
        assertNull(vm.symbolSelection.value, "the open end outside")
    }

    @Test fun theSymbolScaleWidensTheOpeningNotTheStoredEnds() = runTest {
        val vm = withCrescendo()
        vm.tap(Offset(125f, 100f))
        near(2.7265f, assertNotNull(vm.symbolSelection.value).frame.halfSize.height, "at 100 %")
        vm.setSheetScale(2f)
        settle()
        near(4.2496f, assertNotNull(vm.symbolSelection.value).frame.halfSize.height, "at 200 %: (6.899 + 1.6) / 2")
        near(100f, vm.hairpin().x)
        near(130f, vm.hairpin().endX)
    }

    @Test fun aDragInsideTheFrameMovesBothEndsAsOneStep() = runTest {
        val vm = withCrescendo()
        vm.tap(Offset(125f, 100f))
        settle()
        vm.drag(Offset(115f, 100f), Offset(125f, 110f), FrameHit.Inside)
        settle()
        val h = vm.hairpin()
        near(110f, h.x)
        near(110f, h.y)
        near(140f, h.endX)
        near(110f, h.endY)
        assertEquals("hairpin.crescendo", h.kind)
        vm.undo()
        settle()
        near(100f, vm.hairpin().x)
        near(130f, vm.hairpin().endX)
        near(100f, vm.hairpin().endY)
    }
}
