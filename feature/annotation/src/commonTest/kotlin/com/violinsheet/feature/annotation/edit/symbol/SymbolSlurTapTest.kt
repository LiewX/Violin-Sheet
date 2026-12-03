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
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EditSettings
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Slurs (#16 part 3): two-tap placement with its drop rules, and hits on the drawn curve only (eraser, tap, lasso). */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolSlurTapTest {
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

    /** A loaded ViewModel in Edit mode with the Symbol tool and the Slur chosen, Pages 0 and 1 on screen. */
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
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.setMode(Mode.Edit)
        slur(vm)
        return vm
    }

    private fun slur(vm: AnnotationViewModel) = vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Slur, kind = SymbolKind.Slur))

    private fun AnnotationViewModel.tap(at: Offset, page: Int = 0) {
        edit.penDown(page, at, pageSize, reach, FrameHit.Outside)
        edit.penUp(at, moved = false, cancelled = false)
    }

    private fun AnnotationViewModel.drag(from: Offset, to: Offset) {
        edit.penDown(0, from, pageSize, reach, FrameHit.Outside)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = false)
    }

    /** A long slur from (40, 100) to (160, 100), 24 spaces, arched 1.73 spaces (8.67 pt) above: apex (100, 91.33), unselected. */
    private fun AnnotationViewModel.longSlur() {
        drag(Offset(40f, 100f), Offset(160f, 100f))
        edit.clearSelection()
    }

    private fun AnnotationViewModel.start(): Offset? = slurStart.value?.point

    // Two taps

    @Test fun undoAfterAFirstTapCancelsOnlyThatTap() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.tap(Offset(90f, 100f))
        vm.clearSelection()
        vm.tap(Offset(40f, 200f))
        settle()
        assertNotNull(vm.slurStart.value)
        vm.undo()
        settle()
        assertNull(vm.slurStart.value, "the first tap is cancelled")
        assertEquals(1, vm.symbols.value.size, "the slur placed before it stays")
        assertEquals(1, symbolDao.rows.size)
        assertTrue(vm.canUndo.value)
        vm.undo()
        settle()
        assertTrue(vm.symbols.value.isEmpty(), "the next Undo undoes the slur")
    }

    @Test fun aFirstTapLeavesAPendingStartNotSavedNotUndoable() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        settle()
        val pending = assertNotNull(vm.slurStart.value)
        assertEquals(0, pending.pageIndex)
        assertEquals(Offset(40f, 100f), pending.point)
        assertEquals(SymbolKind.Slur, pending.kind)
        assertTrue(vm.symbols.value.isEmpty())
        assertTrue(symbolDao.rows.isEmpty())
        assertNull(vm.symbolPlacing.value)
        assertFalse(vm.canUndo.value, "no undo step (the toolbar enables Undo from slurStart)")
        vm.undo()
        settle()
        assertNull(vm.slurStart.value, "Undo cancels the first tap")
    }

    @Test fun aSecondTapPlacesTheSlurSelectedAsOneUndoStep() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.tap(Offset(90f, 100f))
        settle()
        val s = vm.symbols.value.single()
        assertEquals(Offset(40f, 100f), Offset(s.x, s.y))
        assertEquals(Offset(90f, 100f), Offset(assertNotNull(s.endX), assertNotNull(s.endY)))
        assertEquals(1f, s.bend, "arched above")
        assertEquals(s.id, vm.symbolSelection.value?.ids?.single())
        assertNull(vm.slurStart.value)
        assertEquals("slur", symbolDao.rows.single().kind)
        vm.undo()
        settle()
        assertTrue(vm.symbols.value.isEmpty())
        assertTrue(symbolDao.rows.isEmpty())
        assertFalse(vm.canUndo.value)
    }

    @Test fun aSecondDragShowsTheSlurFromTheStartAndPlacesItAtTheLift() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.edit.penDown(0, Offset(90f, 100f), pageSize, reach, FrameHit.Outside)
        val shown = assertNotNull(vm.symbolPlacing.value)
        assertEquals(Offset(40f, 100f), Offset(shown.x, shown.y))
        vm.edit.dragTo(Offset(120f, 110f))
        vm.edit.penUp(Offset(120f, 110f), moved = true, cancelled = false)
        val s = vm.symbols.value.single()
        assertEquals(Offset(40f, 100f), Offset(s.x, s.y))
        assertEquals(Offset(120f, 100f), Offset(assertNotNull(s.endX), assertNotNull(s.endY)), "horizontal: the pen's y doesn't count")
    }

    @Test fun aSecondTapLowerDownEndsTheSlurAtTheStartsHeight() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.tap(Offset(90f, 160f))
        val s = vm.symbols.value.single()
        assertEquals(Offset(90f, 100f), Offset(assertNotNull(s.endX), assertNotNull(s.endY)))
        assertEquals(1f, s.bend)
    }

    @Test fun aSecondTapStraightBelowTheStartIsTheSameSpot() = runTest {
        // The tap distance measures along x: no zero-length slur, the start stays.
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.tap(Offset(41f, 160f))
        assertTrue(vm.symbols.value.isEmpty())
        assertEquals(Offset(40f, 100f), vm.start())
    }

    @Test fun aSwatchPickedBetweenTheTapsKeepsTheStartAndColoursTheSlur() = runTest {
        val vm = editing()
        val (black, blue) = EditSettings.symbolPalette.default.let { it[0] to it[1] }
        vm.tap(Offset(40f, 100f))
        assertEquals(black, vm.slurStart.value?.colour)
        vm.pickSymbolColour(blue)
        assertEquals(Offset(40f, 100f), vm.start(), "a pick is no tool switch")
        assertEquals(blue, vm.slurStart.value?.colour, "the start dot shows the new colour")
        vm.tap(Offset(90f, 100f))
        settle()
        assertEquals(blue, vm.symbols.value.single().colour, "the colour current at the second tap (Q11)")
        assertEquals(blue, symbolDao.rows.single().colour)
    }

    @Test fun aDragSlurTakesTheColourAtItsPlacement() = runTest {
        val vm = editing()
        val blue = EditSettings.symbolPalette.default[1]
        vm.pickSymbolColour(blue)
        vm.drag(Offset(40f, 100f), Offset(90f, 100f))
        assertEquals(blue, vm.symbols.value.single().colour)
    }

    @Test fun aDragLiftingWithinTheTapDistanceOfItsStartIsTheFirstTap() = runTest {
        val vm = editing()
        vm.drag(Offset(40f, 100f), Offset(41.5f, 100f))
        assertTrue(vm.symbols.value.isEmpty())
        assertEquals(Offset(40f, 100f), vm.start(), "Q12")
    }

    @Test fun aSecondTapOnTheSameSpotPlacesNothingAndKeepsTheStart() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.tap(Offset(41f, 100f))
        assertTrue(vm.symbols.value.isEmpty())
        assertEquals(Offset(40f, 100f), vm.start())
        vm.tap(Offset(90f, 100f))
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun aSecondTapOnASymbolEndsTheSlurThere() = runTest {
        val vm = editing()
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Fingering, kind = SymbolKind.Fingering1))
        vm.tap(Offset(90f, 100f))
        slur(vm)
        vm.tap(Offset(40f, 100f))
        vm.tap(Offset(90f, 100f))
        val (fingering, slur) = vm.symbols.value
        assertEquals(SymbolKind.Fingering1.stored, fingering.kind)
        assertEquals(Offset(90f, 100f), Offset(fingering.x, fingering.y), "the fingering stays put")
        assertEquals(Offset(90f, 100f), Offset(assertNotNull(slur.endX), assertNotNull(slur.endY)))
        assertEquals(slur.id, vm.symbolSelection.value?.ids?.single())
    }

    @Test fun aFirstTapOnAnotherGroupsSymbolSetsTheStartThere() = runTest {
        val vm = editing()
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Fingering, kind = SymbolKind.Fingering1))
        vm.tap(Offset(40f, 100f))
        slur(vm)
        assertNull(vm.symbolSelection.value, "the fingering is no Slur: choosing Slur clears it (#34)")
        vm.tap(Offset(40f, 100f))
        assertEquals(Offset(40f, 100f), vm.start())
        assertNull(vm.symbolSelection.value)
        vm.tap(Offset(90f, 100f))
        val (fingering, slur) = vm.symbols.value
        assertEquals(Offset(40f, 100f), Offset(fingering.x, fingering.y), "the fingering stays put")
        assertEquals(Offset(40f, 100f), Offset(slur.x, slur.y))
    }

    @Test fun aFirstTapOnASlurSelectsItAndStartsNoSlur() = runTest {
        val vm = editing()
        vm.longSlur()
        vm.tap(Offset(100f, 91.33f))
        assertNull(vm.slurStart.value)
        assertEquals(vm.symbols.value.single().id, vm.symbolSelection.value?.ids?.single())
    }

    @Test fun aFirstTapsLostLiftStillSetsTheStart() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        // The pen layer's abandon(): penUp at lastOnPage (still the down point) with moved = true.
        vm.edit.penUp(Offset(40f, 100f), moved = true, cancelled = false)
        assertTrue(vm.symbols.value.isEmpty(), "never a zero-length slur")
        assertEquals(Offset(40f, 100f), vm.start())
    }

    @Test fun aCancelledFirstTapLeavesNoStartAndACancelledSecondKeepsIt() = runTest {
        val vm = editing()
        vm.edit.penDown(0, Offset(40f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(40f, 100f), moved = false, cancelled = true)
        assertNull(vm.slurStart.value)
        vm.tap(Offset(40f, 100f))
        vm.edit.penDown(0, Offset(90f, 100f), pageSize, reach, FrameHit.Outside)
        vm.edit.penUp(Offset(90f, 100f), moved = false, cancelled = true)
        assertTrue(vm.symbols.value.isEmpty())
        assertEquals(Offset(40f, 100f), vm.start())
    }

    @Test fun aPenDownOnAnotherPageStartsAfreshThere() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.tap(Offset(90f, 100f), page = 1)
        assertTrue(vm.symbols.value.isEmpty())
        assertEquals(1, vm.slurStart.value?.pageIndex)
        assertEquals(Offset(90f, 100f), vm.start())
    }

    @Test fun thePendingStartGoesOnAKindToolOrModeSwitch() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        vm.setEditTools(vm.editTools.value.copy(group = SymbolGroup.Fingering, kind = SymbolKind.Fingering1))
        assertNull(vm.slurStart.value, "kind change")
        slur(vm)
        vm.tap(Offset(40f, 100f))
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Lasso))
        assertNull(vm.slurStart.value, "tool change")
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Symbol))
        vm.tap(Offset(40f, 100f))
        vm.setMode(Mode.Ink)
        assertNull(vm.slurStart.value, "mode change")
    }

    @Test fun thePendingStartGoesOnUndoAFingerTapAnEraseAndItsPageOffScreen() = runTest {
        val vm = editing()
        vm.tap(Offset(40f, 100f))
        // Undo runs (a pending start is no gesture in progress, so it doesn't wait) and drops it.
        vm.undo()
        assertNull(vm.slurStart.value, "undo")
        vm.tap(Offset(40f, 100f))
        vm.clearSelection()
        assertNull(vm.slurStart.value, "finger tap")
        vm.tap(Offset(40f, 100f))
        vm.edit.beginErase()
        vm.edit.endErase(cancelled = false)
        assertNull(vm.slurStart.value, "erase")
        vm.tap(Offset(40f, 100f))
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        assertEquals(Offset(40f, 100f), vm.start(), "its Page still on screen")
        vm.onVisiblePages(mapOf(1 to pageSize))
        assertNull(vm.slurStart.value, "its Page off screen")
    }

    // Hits on the drawn curve

    @Test fun aTapUnderTheArchMissesTheSlurAndOnTheCurveSelectsIt() = runTest {
        val vm = editing()
        vm.longSlur()
        vm.setEditTools(vm.editTools.value.copy(chosen = EditTool.Lasso))
        assertTrue(vm.edit.penDown(0, Offset(100f, 97f), pageSize, reach, FrameHit.Outside), "under the arch: a loop starts")
        assertNull(vm.symbolSelection.value)
        assertFalse(vm.edit.penDown(0, Offset(100f, 90f), pageSize, reach, FrameHit.Outside))
        vm.edit.penUp(Offset(100f, 90f), moved = false, cancelled = false)
        assertEquals(vm.symbols.value.single().id, vm.symbolSelection.value?.ids?.single())
    }

    @Test fun withTheSymbolToolATapUnderTheArchStartsANewSlur() = runTest {
        val vm = editing()
        vm.longSlur()
        vm.tap(Offset(100f, 97f))
        assertNull(vm.symbolSelection.value)
        assertEquals(Offset(100f, 97f), vm.start())
    }

    @Test fun theEraserUnderTheArchLeavesTheSlurAndAcrossTheCurveTakesIt() = runTest {
        val vm = editing()
        vm.longSlur()
        settle()
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(70f, 97f), reach)
        vm.edit.eraseAt(0, Offset(130f, 97f), reach)
        vm.edit.endErase(cancelled = false)
        settle()
        assertEquals(1, vm.symbols.value.size, "under the arch")
        assertEquals(1, symbolDao.rows.size)
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(100f, 80f), reach)
        vm.edit.eraseAt(0, Offset(100f, 97f), reach)
        vm.edit.endErase(cancelled = false)
        settle()
        assertTrue(vm.symbols.value.isEmpty(), "across the curve")
        assertTrue(symbolDao.rows.isEmpty())
        vm.undo()
        settle()
        assertEquals(1, vm.symbols.value.size)
        assertEquals(1, symbolDao.rows.size)
    }

    @Test fun theLassoSelectsTheSlurOnlyWhenItsCurveIsWhollyInside() = runTest {
        val vm = editing()
        vm.longSlur()
        fun rect(l: Float, t: Float, r: Float, b: Float) = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))
        vm.edit.loopDone(0, rect(30f, 80f, 120f, 110f))
        assertNull(vm.symbolSelection.value, "partly inside")
        // Holds the arch's ends and the space under it, but the apex pokes out of the top.
        vm.edit.loopDone(0, rect(30f, 93f, 170f, 110f))
        assertNull(vm.symbolSelection.value, "the apex outside")
        vm.edit.loopDone(0, rect(30f, 80f, 170f, 110f))
        assertEquals(vm.symbols.value.single().id, vm.symbolSelection.value?.ids?.single())
    }
}
