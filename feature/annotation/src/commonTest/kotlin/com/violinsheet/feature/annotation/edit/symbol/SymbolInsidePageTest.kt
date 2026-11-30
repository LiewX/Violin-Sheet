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
import com.violinsheet.core.data.symbol.SymbolRow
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * #33: a Symbol is drawn, hit, lassoed, erased and dragged from its place pushed inside its Page, while its stored
 * place changes only when a move or resize saves it. Page 200 × 300, 5 pt per staff space at 100 %; fingering 1's box
 * is 1.17 × 2.54 half size there.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolInsidePageTest {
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

    private val sheetId = 7L
    private val symbolDao = FakeSymbolDao()
    private var nextId = 100L
    private val pageSize = Size(200f, 300f)
    private val page = Rect(Offset.Zero, pageSize)
    private val reach = 0.5f

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    /** A loaded ViewModel in Edit mode with the Symbol tool (fingering 1), Page 0 on screen. */
    private fun TestScope.editing(): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(NoInk(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(NoSettings(), backgroundScope), EraserMemory(),
                    noScales(backgroundScope), NO_STAFF,
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.setMode(Mode.Edit)
        return vm
    }

    private fun AnnotationViewModel.tap(at: Offset, hit: FrameHit = FrameHit.Outside) {
        edit.penDown(0, at, pageSize, reach, hit)
        edit.penUp(at, moved = false, cancelled = false)
    }

    private fun AnnotationViewModel.drag(from: Offset, to: Offset, hit: FrameHit = FrameHit.Outside) {
        edit.penDown(0, from, pageSize, reach, hit)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = false)
    }

    private fun AnnotationViewModel.tool(tool: EditTool) = setEditTools(editTools.value.copy(chosen = tool))

    private fun AnnotationViewModel.frameCentre(): Offset = assertNotNull(symbolSelection.value).frame.center

    private fun near(expected: Float, actual: Float) = assertTrue(abs(expected - actual) < 1e-3f, "expected $expected, got $actual")

    private fun row(id: Long, x: Float, y: Float) = SymbolRow(id, sheetId, 0, "fingering.1", x, y, 1f, 0xFF000000.toInt(), null, null, null)

    private fun stored(id: Long) = symbolDao.rows.single { it.id == id }

    /** Every saved row's id, place and scale (SymbolRow has no value equality). */
    private fun places() = symbolDao.rows.map { listOf(it.id.toFloat(), it.x, it.y, it.scale) }

    /** The saved row [id] is exactly at ([x], [y]), scale 1: as it was loaded. */
    private fun assertStored(id: Long, x: Float, y: Float) = assertEquals(listOf(x, y, 1f), stored(id).let { listOf(it.x, it.y, it.scale) })

    private fun fingering(x: Float, y: Float) = Symbol(1, 0, "fingering.1", x, y, 1f, 0)

    /** A loop (Page points) around x [left]..[right], y 140..160. */
    private fun loop(left: Float, right: Float) = listOf(Offset(left, 140f), Offset(right, 140f), Offset(right, 160f), Offset(left, 160f))

    @Test fun pushedInsideMovesAGlyphTheLeast() {
        val pushed = pushedInside(fingering(199.5f, 150f), page, 5f)
        near(198.83f, pushed.x)
        near(150f, pushed.y)
        val inside = fingering(100f, 150f)
        assertSame(inside, pushedInside(inside, page, 5f))
    }

    @Test fun pushedInsideMovesASlurBelowTheTopByItsArch() {
        val slur = Symbol(1, 0, "slur", 40f, 1f, 1f, 0, endX = 80f, endY = 1f, bend = 1f)
        val pushed = pushedInside(slur, page, 5f)
        near(6.94f, pushed.y)
        near(6.94f, assertNotNull(pushed.endY))
        near(40f, pushed.x)
        near(80f, assertNotNull(pushed.endX))
    }

    @Test fun aSliderChangeAndBackLeavesTheStoredPlace() = runTest {
        val vm = editing()
        vm.tap(Offset(199.5f, 150f))
        settle()
        val saved = places()
        near(198.83f, symbolDao.rows.single().x)
        vm.setSheetScale(2f)
        settle()
        assertEquals(saved, places())
        near(197.66f, vm.frameCentre().x)
        assertTrue(assertNotNull(vm.symbolSelection.value).frame.let { it.center.x + it.halfSize.width } <= 200f + 1e-3f)
        vm.setSheetScale(1f)
        settle()
        assertEquals(saved, places())
        near(198.83f, vm.frameCentre().x)
    }

    @Test fun atTheLeftAndBottomEdgesTheSliderDrawsItInsideAndLeavesTheStoredPlace() = runTest {
        // Fingering 1's box is 2.34 × 5.08 pt at 100 % (half 1.17 × 2.54), twice that at 200 %.
        val vm = editing()
        vm.tap(Offset(0.5f, 299.5f))
        settle()
        val id = vm.symbols.value.single().id
        near(1.17f, stored(id).x)
        near(297.46f, stored(id).y)
        val saved = places()
        vm.setSheetScale(2f)
        settle()
        assertEquals(saved, places(), "stored unchanged")
        near(2.34f, vm.frameCentre().x)
        near(294.92f, vm.frameCentre().y)
        vm.setSheetScale(1f)
        settle()
        assertEquals(saved, places())
    }

    @Test fun inASpreadALegacySymbolIsPushedInsideItsOwnPage() = runTest {
        // Page 1 of a landscape spread, stored across its left edge (towards Page 0): drawn at x 1.17 on Page 1.
        symbolDao.rows += SymbolRow(5, sheetId, 1, "fingering.1", -5f, 150f, 1f, 0xFF000000.toInt(), null, null, null)
        val vm = editing()
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.edit.penDown(1, Offset(1.17f, 150f), pageSize, reach, FrameHit.Outside)
        vm.edit.dragTo(Offset(11.17f, 150f))
        vm.edit.penUp(Offset(11.17f, 150f), moved = true, cancelled = false)
        settle()
        val moved = stored(5)
        assertEquals(1, moved.pageIndex, "it stays on Page 1")
        near(11.17f, moved.x)
        near(150f, moved.y)
        vm.undo()
        settle()
        assertEquals(-5f, stored(5).x)
    }

    @Test fun aMoveAfterTheSliderStartsFromTheDrawnPlace() = runTest {
        val vm = editing()
        vm.tap(Offset(199.5f, 150f))
        vm.setSheetScale(2f)
        val id = vm.symbols.value.single().id
        vm.drag(Offset(197.66f, 150f), Offset(247.66f, 170f), FrameHit.Inside)
        settle()
        near(197.66f, stored(id).x)
        near(170f, stored(id).y)
        vm.undo()
        settle()
        near(198.83f, stored(id).x)
        near(150f, stored(id).y)
    }

    @Test fun aLegacySymbolAcrossTheEdgeIsDrawnInsideAndUnchangedUntilMoved() = runTest {
        symbolDao.rows += row(5, 210f, 150f)
        val vm = editing()
        assertStored(5, 210f, 150f)
        vm.tap(Offset(198.83f, 150f))
        settle()
        assertEquals(setOf(5L), vm.symbolSelection.value?.ids)
        near(198.83f, vm.frameCentre().x)
        assertStored(5, 210f, 150f)
        assertFalse(vm.canUndo.value)
    }

    @Test fun aLegacySymbolsFirstMovePushesItInsideAndUndoRestoresIt() = runTest {
        symbolDao.rows += row(5, 210f, 150f)
        val vm = editing()
        vm.drag(Offset(198.83f, 150f), Offset(188.83f, 150f))
        settle()
        near(188.83f, stored(5).x)
        near(150f, stored(5).y)
        vm.undo()
        settle()
        assertStored(5, 210f, 150f)
        assertFalse(vm.canUndo.value)
    }

    @Test fun aLegacySymbolDraggedIntoItsEdgeIsNoStep() = runTest {
        symbolDao.rows += row(5, 210f, 150f)
        val vm = editing()
        vm.drag(Offset(198.83f, 150f), Offset(228.83f, 150f))
        settle()
        assertFalse(vm.canUndo.value)
        assertStored(5, 210f, 150f)
    }

    @Test fun aSliderPushedSymbolDraggedIntoItsEdgeIsNoStep() = runTest {
        val vm = editing()
        vm.tap(Offset(199.5f, 150f))
        vm.setSheetScale(2f)
        settle()
        val saved = places()
        vm.drag(Offset(197.66f, 150f), Offset(227.66f, 150f), FrameHit.Inside)
        settle()
        assertEquals(saved, places())
        vm.undo() // the placement: the drag added no step
        settle()
        assertTrue(symbolDao.rows.isEmpty())
    }

    @Test fun aLegacySymbolsResizeStartsFromTheDrawnPlace() = runTest {
        symbolDao.rows += row(5, 210f, 150f)
        val vm = editing()
        vm.tap(Offset(198.83f, 150f))
        val corner = assertNotNull(vm.symbolSelection.value).frame.corners()[0]
        vm.drag(corner, Offset(198.83f, 150f), FrameHit.Corner(0))
        settle()
        val s = stored(5)
        assertNotEquals(210f, s.x)
        assertTrue(s.x + 1.17f * s.scale <= 200f + 1e-3f, "right edge ${s.x + 1.17f * s.scale}")
        assertTrue(s.scale < 1f, "scale ${s.scale}")
    }

    @Test fun aGroupMovePushesTheMemberAcrossAndMovesTheRest() = runTest {
        symbolDao.rows += row(5, 210f, 150f)
        symbolDao.rows += row(6, 100f, 150f)
        val vm = editing()
        vm.tool(EditTool.Lasso)
        vm.edit.loopDone(0, loop(90f, 200f))
        assertEquals(setOf(5L, 6L), vm.symbolSelection.value?.ids)
        vm.drag(Offset(150f, 150f), Offset(140f, 155f), FrameHit.Inside)
        settle()
        near(188.83f, stored(5).x)
        near(155f, stored(5).y)
        near(90f, stored(6).x)
        near(155f, stored(6).y)
        vm.undo()
        settle()
        assertStored(5, 210f, 150f)
        assertStored(6, 100f, 150f)
        assertFalse(vm.canUndo.value)
    }

    @Test fun theEraserAndTheLassoFindTheDrawnPlace() = runTest {
        symbolDao.rows += row(5, 210f, 150f)
        val vm = editing()
        vm.tool(EditTool.Lasso)
        vm.edit.loopDone(0, loop(195f, 200f))
        assertEquals(setOf(5L), vm.symbolSelection.value?.ids)
        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(198.83f, 150f), reach)
        vm.edit.endErase(cancelled = false)
        settle()
        assertTrue(vm.symbols.value.isEmpty())
        assertTrue(symbolDao.rows.isEmpty())
        vm.undo()
        settle()
        assertStored(5, 210f, 150f)
    }
}
