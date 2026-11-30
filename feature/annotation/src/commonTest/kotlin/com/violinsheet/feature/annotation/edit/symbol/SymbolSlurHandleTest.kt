package com.violinsheet.feature.annotation.edit.symbol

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

/** A selected slur's handle dots (#16 part 4): end and apex drags, their limits, one undo step each, the catch. */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolSlurHandleTest {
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

    /** Edit mode, Symbol tool on the Slur, Page 0 on screen, a slur (40, 100) → (80, 100) placed and selected, above. */
    private fun TestScope.withSlur(from: Offset = Offset(40f, 100f), to: Offset = Offset(80f, 100f)): AnnotationViewModel {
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

    private fun AnnotationViewModel.slur(): Symbol = symbols.value.single { it.kind == "slur" }

    private fun near(expected: Float, actual: Float?, what: String = "") =
        assertTrue(actual != null && abs(expected - actual) < 1e-3f, "$what expected $expected, got $actual")

    @Test fun aSlurAloneHasDotsSeveralHaveNone() = runTest {
        val vm = withSlur()
        val selected = assertNotNull(vm.symbolSelection.value)
        assertEquals(vm.slur(), selected.slur?.symbol)
        assertFalse(selected.resizable)
        val glyph = Symbol(1, 0, SymbolKind.Fingering1.stored, 10f, 10f, 1f, 0)
        assertNull(selectionOf(listOf(vm.slur(), glyph), { 5f }).slur, "a multiple selection keeps its frame, no dots")
        assertNull(selectionOf(listOf(glyph), { 5f }).slur)
    }

    @Test fun theEndDotMovesOnlyTheEndsXAsOneStep() = runTest {
        val vm = withSlur()
        vm.handle(SlurHandle.End, Offset(80f, 100f), Offset(90f, 120f))
        settle()
        val s = vm.slur()
        assertEquals(Offset(40f, 100f), Offset(s.x, s.y))
        near(90f, s.endX)
        near(100f, s.endY, "the pen's y doesn't count")
        near(1f, s.bend)
        near(90f, symbolDao.rows.single().endX)
        assertEquals(s.id, vm.symbolSelection.value?.ids?.single(), "still selected")
        vm.undo()
        near(80f, vm.slur().endX)
        near(100f, vm.slur().endY)
        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "the placement was the step before")
    }

    @Test fun theStartDotMovesOnlyTheStartsX() = runTest {
        val vm = withSlur()
        vm.handle(SlurHandle.Start, Offset(40f, 100f), Offset(30f, 90f))
        val s = vm.slur()
        assertEquals(Offset(30f, 100f), Offset(s.x, s.y))
        near(80f, s.endX)
        near(1f, s.bend)
        assertEquals(1f, s.scale)
    }

    @Test fun theDotMovesByThePensOffsetNotToThePen() = runTest {
        val vm = withSlur()
        // Down 1 pt beside the end's dot: the end moves by the drag, it doesn't jump under the pen.
        vm.handle(SlurHandle.End, Offset(81f, 100f), Offset(91f, 100f))
        near(90f, vm.slur().endX)
    }

    @Test fun theDirectionDotFlipsOnlyPastOneStaffSpaceAcrossAsOneStep() = runTest {
        val vm = withSlur()
        // The chord at y 100, the slur above, 5 pt per staff space; the dot above the apex (60, 93.6).
        vm.handle(SlurHandle.Direction, Offset(60f, 92f), Offset(60f, 102.5f))
        settle()
        near(1f, vm.slur().bend, "half a space across: no flip")
        vm.handle(SlurHandle.Direction, Offset(60f, 92f), Offset(60f, 110f))
        settle()
        near(-1f, vm.slur().bend, "two spaces across: below")
        near(-1f, symbolDao.rows.single().bend)
        assertEquals(Offset(40f, 100f), Offset(vm.slur().x, vm.slur().y), "the ends stay")
        vm.undo()
        near(1f, vm.slur().bend, "one undo restores it")
        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "the drag without a flip was no step")
    }

    @Test fun theFlipSpringsBackWhenThePenComesBackWithinOneSpace() = runTest {
        val vm = withSlur()
        vm.edit.penDown(0, Offset(60f, 92f), pageSize, reach, FrameHit.Corner(SlurHandle.Direction.ordinal))
        vm.edit.dragTo(Offset(60f, 110f))
        near(-1f, vm.symbolSelection.value?.reshaped?.bend, "shown flipped")
        vm.edit.dragTo(Offset(60f, 104f))
        near(1f, vm.symbolSelection.value?.reshaped?.bend, "shown unflipped again")
        vm.edit.penUp(Offset(60f, 104f), moved = true, cancelled = false)
        settle()
        near(1f, vm.slur().bend)
        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "no step")
    }

    @Test fun anEndDraggedOntoTheOtherStaysTwoPointsFromIt() = runTest {
        val vm = withSlur()
        vm.handle(SlurHandle.End, Offset(80f, 100f), Offset(40.5f, 100f))
        near(42f, vm.slur().endX)
        near(100f, vm.slur().endY)
        vm.handle(SlurHandle.End, Offset(42f, 100f), Offset(40f, 100f))
        near(MIN_SLUR_LENGTH, abs(vm.slur().endX!! - 40f), "right on it: still 2 pt off")
        near(100f, vm.slur().endY)
    }

    @Test fun anEndStaysOnThePage() = runTest {
        val vm = withSlur(Offset(40f, 10f), Offset(80f, 10f))
        vm.handle(SlurHandle.End, Offset(80f, 10f), Offset(500f, 500f))
        near(200f, vm.slur().endX)
        near(10f, vm.slur().endY)
    }

    @Test fun aStillLiftOrACancelIsNoStep() = runTest {
        val vm = withSlur()
        val before = vm.slur()
        vm.edit.penDown(0, Offset(80f, 100f), pageSize, reach, FrameHit.Corner(SlurHandle.End.ordinal))
        vm.edit.penUp(Offset(80f, 100f), moved = false, cancelled = false)
        vm.edit.penDown(0, Offset(80f, 100f), pageSize, reach, FrameHit.Corner(SlurHandle.End.ordinal))
        vm.edit.dragTo(Offset(120f, 100f))
        vm.edit.penUp(Offset(120f, 100f), moved = true, cancelled = true)
        assertEquals(before, vm.slur())
        val selected = assertNotNull(vm.symbolSelection.value)
        assertNull(selected.reshaped)
        assertEquals(frameAround(listOf(before)) { 5f }, selected.frame, "the frame is back on the stored slur")
        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "only the placement was a step")
    }

    @Test fun duringTheDragTheReshapedSlurIsShownNotSaved() = runTest {
        val vm = withSlur()
        vm.edit.penDown(0, Offset(80f, 100f), pageSize, reach, FrameHit.Corner(SlurHandle.End.ordinal))
        vm.edit.dragTo(Offset(120f, 100f))
        val selected = assertNotNull(vm.symbolSelection.value)
        near(120f, selected.reshaped?.endX)
        near(120f, selected.slur?.symbol?.endX, "the dots follow")
        assertTrue(selected.frame.center.x > 70f, "the frame follows (it was centred at 60)")
        near(80f, vm.slur().endX, "not saved yet")
    }

    @Test fun withTheSymbolToolADragUnderTheArchMovesTheSelectedSlur() = runTest {
        val vm = withSlur()
        val slur = vm.slur()
        // Under the arch, inside the frame: the pen layer's catch is Move there (EditCatchTest, #34).
        vm.edit.penDown(0, Offset(60f, 98f), pageSize, reach, FrameHit.Inside)
        vm.edit.dragTo(Offset(70f, 98f))
        vm.edit.penUp(Offset(70f, 98f), moved = true, cancelled = false)
        assertEquals(1, vm.symbols.value.size)
        near(slur.x + 10f, vm.slur().x)
        near(assertNotNull(slur.endX) + 10f, vm.slur().endX)
        near(slur.y, vm.slur().y)
        assertNotNull(vm.symbolSelection.value?.slur, "still selected")
    }

    @Test fun withFingeringChosenATapUnderTheArchPlacesANewSymbolAndLeavesTheSlur() = runTest {
        val vm = withSlur()
        val slur = vm.slur()
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Fingering, kind = SymbolKind.Fingering1))
        assertNull(vm.symbolSelection.value, "another group clears the slur's selection (#34)")
        vm.edit.penDown(0, Offset(60f, 98f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(60f, 98f), moved = false, cancelled = false)
        assertEquals(2, vm.symbols.value.size)
        assertEquals(slur, vm.slur())
        assertEquals(SymbolKind.Fingering1.stored, vm.symbols.value.last().kind)
    }

    @Test fun theDirectionDotFlipsInPurePageMathReadingAnOldMagnitudeBySign() {
        // A row from Parts 2–5: a stored arch height of 6 pt reads as above.
        val s = Symbol(1, 0, "slur", 40f, 100f, 1f, 0, 80f, 100f, 6f)
        val page = Rect(0f, 0f, 200f, 300f)
        assertEquals(s, reshaped(s, SlurHandle.Direction, Offset(70f, 104f), page, 5f), "0.8 space across: unchanged")
        near(-1f, reshaped(s, SlurHandle.Direction, Offset(70f, 106f), page, 5f).bend, "only the normal part counts")
        // A right-to-left chord: its normal still points up, so above stays positive.
        val back = s.copy(x = 80f, endX = 40f)
        assertEquals(back, reshaped(back, SlurHandle.Direction, Offset(60f, 92f), page, 5f), "on its own side")
        near(-1f, reshaped(back, SlurHandle.Direction, Offset(60f, 106f), page, 5f).bend)
        // Stored below (−12): a pen above the chord flips it up.
        near(1f, reshaped(s.copy(bend = -12f), SlurHandle.Direction, Offset(60f, 90f), page, 5f).bend)
    }

    @Test fun anEndPushedOffTheOtherAtThePageEdgeGoesToItsOtherSide() {
        // The start on the Page's right edge: an end dragged onto it from the right can't go past the edge.
        val s = Symbol(1, 0, "slur", 200f, 100f, 1f, 0, 160f, 100f, 1f)
        val page = Rect(0f, 0f, 200f, 300f)
        near(198f, reshaped(s, SlurHandle.End, Offset(199.5f, 100f), page, 5f).endX)
    }

    @Test fun anOldTiltedSlursEndDragKeepsThatEndsStoredY() {
        val s = Symbol(1, 0, "slur", 40f, 100f, 1f, 0, 80f, 120f, -12f)
        val page = Rect(0f, 0f, 200f, 300f)
        val moved = reshaped(s, SlurHandle.End, Offset(90f, 50f), page, 5f)
        assertEquals(s.copy(endX = 90f), moved)
        assertEquals(s.copy(x = 30f), reshaped(s, SlurHandle.Start, Offset(30f, 10f), page, 5f))
    }
}
