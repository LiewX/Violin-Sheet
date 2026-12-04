package com.violinsheet.feature.annotation

import com.violinsheet.core.data.ink.InkDao
import com.violinsheet.core.data.ink.InkRepository
import com.violinsheet.core.data.ink.InkStrokeRow
import com.violinsheet.core.data.settings.SettingDao
import com.violinsheet.core.data.settings.SettingValue
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.text.TextBoxRow
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.noScales
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.ink.DragKind
import com.violinsheet.core.ink.EraseMode
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.decodeInkPoints
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.InkPoint
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.StrokeTool
import com.violinsheet.core.ink.encodeInkPoints
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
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

@OptIn(ExperimentalCoroutinesApi::class)
class AnnotationViewModelTest {
    /**
     * In-memory stand-in for the Room DAO (insert replaces). An insert takes longer than a delete, as a real one can,
     * so writes started side by side would land out of order.
     */
    private class FakeInkDao : InkDao {
        val rows = mutableListOf<InkStrokeRow>()
        /** The load reads the rows after this long, and returns them this much later. */
        var readAfterMillis = 0L
        var returnAfterMillis = 0L
        var deleteMillis = 0L
        var failWrites = false
        var failDeletes = false

        override suspend fun forSheet(sheetId: Long): List<InkStrokeRow> {
            delay(readAfterMillis)
            val snapshot = rows.filter { it.sheetId == sheetId }.sortedBy { it.id }
            delay(returnAfterMillis)
            return snapshot
        }

        override suspend fun insert(rows: List<InkStrokeRow>) {
            delay(10)
            check(!failWrites) { "disk full" }
            val ids = rows.map { it.id }.toSet()
            this.rows.removeAll { it.id in ids } // REPLACE
            this.rows += rows
        }

        override suspend fun delete(ids: List<Long>) {
            delay(deleteMillis)
            check(!failDeletes) { "disk full" }
            rows.removeAll { it.id in ids }
        }

        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) =
            rows.filter { it.id in ids && it.sheetId != sheetId }.map { it.id }
    }

    /** Stored Settings by key; empty means every Setting is at its declared default. Writes go to [saved]. */
    /** Settings as stored: a save is read back by the next ViewModel, as in the app. */
    private class FakeSettings(initial: Map<String, String> = emptyMap()) : SettingDao {
        private val stored = initial.toMutableMap()
        val saved = mutableListOf<SettingValue>()
        override fun observe(key: String) = flowOf(stored[key])
        override suspend fun upsert(value: SettingValue) {
            saved += value
            stored[value.key] = value.value
        }
        override suspend fun delete(key: String) {
            stored -= key
        }
    }

    private var settingsDao = FakeSettings()

    private val dao = FakeInkDao()
    private val symbolDao = FakeSymbolDao()
    private val sheetId = 7L

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun stroke(id: Long) = InkStroke(id, 0, 0xFF000000.toInt(), 1.5f, listOf(InkPoint(1f, id.toFloat(), 0.5f, 0)), StrokeTool.Pen)

    /** Ids given to pieces that can't keep their stroke's place. */
    private var nextFallbackId = 1_000_000L

    /** A straight 1 pt stroke along y = [y] from x = 0 to 100, a point every 1 pt. */
    private fun line(id: Long, y: Float, page: Int = 0) =
        InkStroke(id, page, 0xFF000000.toInt(), 1f, List(101) { InkPoint(it.toFloat(), y, 0.5f, it.toLong()) }, StrokeTool.Pen)

    /** One erase gesture through [points] (Page 0), as InkLayer reports it. */
    private fun AnnotationViewModel.eraseThrough(eraser: Eraser, points: List<Offset>, cancelled: Boolean = false) {
        beginErase(eraser)
        for (p in points) eraseAt(0, p)
        endErase(cancelled)
    }

    private fun savedPoints(id: Long) = dao.rows.single { it.id == id }.points.size

    /** One per test, like the app's: every ViewModel of the test shares its queue. */
    private var ink: InkRepository? = null

    /** Created through [store] as the app does, so clearing the store runs the ViewModel's onCleared. */
    private fun TestScope.viewModel(store: ViewModelStore = ViewModelStore()): AnnotationViewModel {
        val repository = ink ?: InkRepository(dao, backgroundScope).also { ink = it }
        val factory = viewModelFactory {
            initializer { AnnotationViewModel(sheetId, repository, SymbolRepository(symbolDao, backgroundScope), SettingsStore(settingsDao, backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF) { nextFallbackId++ } }
        }
        return ViewModelProvider.create(store, factory)[AnnotationViewModel::class]
    }

    /** Runs everything due, including the writer in backgroundScope, which advanceUntilIdle leaves alone. */
    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun AnnotationViewModel.ids() = strokes.value.map { it.id }

    private fun savedIds() = dao.rows.map { it.id }.toSet()

    @Test fun undoRemovesLastStrokeAndRedoPutsItBack() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(stroke(1)))
        vm.addStrokes(listOf(stroke(2)))

        vm.undo()
        settle()
        assertEquals(listOf(1L), vm.ids())
        assertEquals(setOf(1L), savedIds())

        vm.redo()
        settle()
        assertEquals(listOf(1L, 2L), vm.ids())
        assertEquals(setOf(1L, 2L), savedIds())
    }

    @Test fun strokeSplitAcrossPagesIsOneUndoStep() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(stroke(1)))
        // One stroke drawn across a spread: a part on each Page.
        vm.addStrokes(listOf(line(2000, y = 10f, page = 0), line(2001, y = 10f, page = 1)))
        settle()
        assertEquals(mapOf(1L to 0, 2000L to 0, 2001L to 1), dao.rows.associate { it.id to it.pageIndex })

        vm.undo()
        settle()
        assertEquals(listOf(1L), vm.ids())
        assertEquals(setOf(1L), savedIds())

        vm.redo()
        settle()
        assertEquals(listOf(1L, 2000L, 2001L), vm.ids())
        assertEquals(mapOf(1L to 0, 2000L to 0, 2001L to 1), dao.rows.associate { it.id to it.pageIndex })
    }

    @Test fun erasingOnePartOfASplitStrokeLeavesTheOther() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(2000, y = 10f, page = 0), line(2001, y = 10f, page = 1)))
        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(1, Offset(50f, 10f))
        vm.endErase(cancelled = false)
        settle()
        assertEquals(listOf(2000L), vm.ids())
        assertEquals(setOf(2000L), savedIds())

        vm.undo()
        settle()
        assertEquals(listOf(2000L, 2001L), vm.ids())
        assertEquals(mapOf(2000L to 0, 2001L to 1), dao.rows.associate { it.id to it.pageIndex })

        vm.undo()
        settle()
        assertEquals(emptyList(), vm.ids())
        assertEquals(emptySet(), savedIds())
    }

    @Test fun quickDrawUndoRedoLeavesDatabaseMatchingScreen() = runTest {
        val vm = viewModel()
        vm.addStrokes(listOf(stroke(1)))
        vm.undo()
        vm.redo()
        vm.undo()
        vm.redo()
        settle()
        assertEquals(listOf(1L), vm.ids())
        assertEquals(setOf(1L), savedIds())
        assertFalse(vm.saveFailed.value)

        vm.undo()
        settle()
        assertEquals(emptySet(), savedIds())
    }

    /**
     * Through the ViewModel an undone stroke is always the last one (undo only takes back the newest change, and saved
     * strokes load in front), so this checks the shift for loaded strokes. Redo at a place mid-list is checked on
     * [putBack] directly, below.
     */
    @Test fun redoKeepsPlaceWhenSavedStrokesLoadInBetween() = runTest {
        dao.rows += storedRow(sheetId, stroke(100))
        dao.readAfterMillis = 50
        val vm = viewModel()
        vm.addStrokes(listOf(stroke(1)))
        vm.undo()
        settle()
        assertEquals(listOf(100L), vm.ids())

        vm.redo()
        assertEquals(listOf(100L, 1L), vm.ids())
    }

    @Test fun strokeUndoneWhileSavedStrokesLoadStaysUndone() = runTest {
        dao.readAfterMillis = 20
        dao.returnAfterMillis = 100
        val vm = viewModel()
        vm.addStrokes(listOf(stroke(1)))
        // Saved before the load's read, so the load returns it; undone before the load finishes.
        advanceTimeBy(30)
        vm.undo()
        settle()
        assertEquals(emptyList(), vm.ids())
        assertEquals(emptySet(), savedIds())
    }

    @Test fun undoAndRedoEnabledOnlyWithSomethingToDo() = runTest {
        val vm = viewModel()
        assertFalse(vm.canUndo.value)
        assertFalse(vm.canRedo.value)
        vm.addStrokes(listOf(stroke(1)))
        assertTrue(vm.canUndo.value)
        vm.undo()
        assertFalse(vm.canUndo.value)
        assertTrue(vm.canRedo.value)
        vm.addStrokes(listOf(stroke(2)))
        assertFalse(vm.canRedo.value)
    }

    @Test fun undoneStrokeStaysGoneWhenSheetIsReopenedAtOnce() = runTest {
        val firstOpening = ViewModelStore()
        val vm = viewModel(firstOpening)
        settle()
        vm.addStrokes(listOf(stroke(1)))
        vm.undo()
        firstOpening.clear() // the Sheet closes before the insert and delete have landed
        // The new opening's load reads between the insert (done at 10 ms) and the delete (done at 20 ms) unless it
        // waits behind them in the shared queue.
        dao.deleteMillis = 10
        dao.readAfterMillis = 15
        val reopened = viewModel()
        settle()
        assertEquals(emptyList(), reopened.ids())
        assertEquals(emptySet(), savedIds())
    }

    @Test fun aSheetStartsOnEachPalettesFirstColourAndMiddlePresetNotOnToolbarChanges() = runTest {
        settingsDao = FakeSettings(
            mapOf(
                InkSettings.penPalette.key to InkSettings.penPalette.encode(listOf(0xFF123456.toInt(), 0xFF000000.toInt())),
                InkSettings.penSizes.key to InkSettings.penSizes.encode(listOf(1f, 2f, 4f)),
                InkSettings.highlighterPalette.key to InkSettings.highlighterPalette.encode(listOf(HIGHLIGHTER_COLOURS[2].argb, HIGHLIGHTER_COLOURS[0].argb)),
            ),
        )
        val first = viewModel()
        settle()
        val stored = first.tools.value
        assertEquals(0xFF123456.toInt(), stored.pen.colour)
        assertEquals(2f, stored.pen.size)
        assertEquals(HIGHLIGHTER_COLOURS[2].argb, stored.highlighter.colour)
        assertEquals(HIGHLIGHTER_SIZES[1], stored.highlighter.size)
        first.setTools(stored.copy(pen = stored.pen.copy(colour = 0xFF000000.toInt(), size = 1f)))

        val reopened = viewModel()
        settle()
        assertEquals(stored.pen, reopened.tools.value.pen)
        assertEquals(stored.highlighter, reopened.tools.value.highlighter)
    }

    @Test fun addedColoursAndEditedPresetsAreSavedAndReachTheNextSheet() = runTest {
        val first = viewModel()
        settle()
        first.setTools(first.tools.value.withColourAdded(Tool.Pen, 0xFF6D4C41.toInt()))
        val (sorted, _) = first.tools.value.withPreset(Tool.Pen, 1, 0.5f).withPresetsSorted(Tool.Pen, 1, from = 1.5f)
        first.setTools(first.tools.value.withPreset(Tool.Pen, 1, 0.5f), save = false)
        first.setTools(sorted)
        settle()

        val reopened = viewModel()
        settle()
        assertEquals(PEN_COLOURS.map { it.argb } + 0xFF6D4C41.toInt(), reopened.tools.value.palettes.pen)
        assertEquals(listOf(0.5f, 0.75f, 3f), reopened.tools.value.sizes.pen)
        // The colour and size chosen are this Sheet's: the next one starts from the first colour and the middle preset.
        assertEquals(PEN_COLOURS[0].argb, reopened.tools.value.pen.colour)
        assertEquals(0.75f, reopened.tools.value.pen.size)
    }

    @Test fun aPresetDragIsSavedOnceOnRelease() = runTest {
        val vm = viewModel()
        settle()
        listOf(1.75f, 2f, 2.25f).forEach { vm.setTools(vm.tools.value.withPreset(Tool.Pen, 1, it), save = false) }
        settle()
        assertTrue(settingsDao.saved.none { it.key == InkSettings.penSizes.key })
        vm.setTools(vm.tools.value.withPresetsSorted(Tool.Pen, 1, from = 1.5f).first)
        settle()
        assertEquals(listOf("0.75,2.25,3.0"), settingsDao.saved.filter { it.key == InkSettings.penSizes.key }.map { it.value })
    }

    @Test fun anEraserSizeWhosePresetChangedStartsAtTheMiddlePreset() = runTest {
        settingsDao = FakeSettings(mapOf(InkSettings.eraserSizes.key to InkSettings.eraserSizes.encode(listOf(5f, 10f, 20f))))
        val vm = viewModel()
        settle()
        assertEquals(10f, vm.tools.value.eraser.size)
    }

    @Test fun failedWriteSetsSaveFailed() = runTest {
        dao.failWrites = true
        val vm = viewModel()
        vm.addStrokes(listOf(stroke(1)))
        settle()
        assertTrue(vm.saveFailed.value)
        assertEquals(listOf(1L), vm.ids())
    }

    @Test fun failedDeleteOnUndoSetsSaveFailed() = runTest {
        dao.failDeletes = true
        val vm = viewModel()
        vm.addStrokes(listOf(stroke(1)))
        settle()
        assertFalse(vm.saveFailed.value)

        vm.undo()
        settle()
        assertTrue(vm.saveFailed.value)
        assertEquals(emptyList(), vm.ids())
    }

    @Test fun putBackReturnsSeveralItemsToTheirPlacesMidList() {
        // a b c d e with b and d taken out leaves a c e.
        val (left, removed) = listOf("a", "b", "c", "d", "e").takeOut { it == "b" || it == "d" }
        assertEquals(listOf("a", "c", "e"), left)
        assertEquals(listOf("a", "b", "c", "d", "e"), left.putBack(removed))
        // Two saved strokes loaded in front since: every place shifts by two.
        assertEquals(listOf("x", "y", "a", "b", "c", "d", "e"), (listOf("x", "y") + left).putBack(removed))
    }

    @Test fun strokeEraserRemovesWholeStrokesItTouchesAsOneUndoStep() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f)))
        vm.addStrokes(listOf(line(2000, y = 50f)))
        vm.addStrokes(listOf(line(3000, y = 0f, page = 1))) // same spot, other Page
        vm.addStrokes(listOf(line(4000, y = 0f)))

        // Down at (50, -20), across both strokes at y = 0, up past them.
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), listOf(Offset(50f, -20f), Offset(50f, 20f)))
        settle()
        assertEquals(listOf(2000L, 3000L), vm.ids())
        assertEquals(setOf(2000L, 3000L), savedIds())

        vm.undo()
        settle()
        assertEquals(listOf(1000L, 2000L, 3000L, 4000L), vm.ids())
        assertEquals(setOf(1000L, 2000L, 3000L, 4000L), savedIds())

        vm.redo()
        settle()
        assertEquals(listOf(2000L, 3000L), vm.ids())
        assertEquals(setOf(2000L, 3000L), savedIds())
    }

    @Test fun areaEraserCutsAStrokeIntoPiecesThatKeepItsPlace() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f)))
        vm.addStrokes(listOf(line(2000, y = 5f))) // on top, out of the eraser's reach

        vm.eraseThrough(Eraser(EraseMode.Area, 4f), listOf(Offset(50f, -3f), Offset(50f, 1f)))
        settle()
        assertEquals(listOf(1000L, 1001L, 2000L), vm.ids())
        assertEquals(setOf(1000L, 1001L, 2000L), savedIds())
        val (left, right) = vm.strokes.value
        assertTrue(left.points.last().x < 48f && right.points.first().x > 52f)

        vm.undo()
        settle()
        assertEquals(listOf(line(1000, 0f), line(2000, 5f)), vm.strokes.value)
        assertEquals(setOf(1000L, 2000L), savedIds())
        assertEquals(encodeInkPoints(line(1000, 0f).points).size, savedPoints(1000))

        vm.redo()
        settle()
        assertEquals(listOf(1000L, 1001L, 2000L), vm.ids())
        assertEquals(setOf(1000L, 1001L, 2000L), savedIds())
    }

    @Test fun gestureThatCutsItsOwnPiecesIsStillOneStep() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f)))

        // Two dabs in one gesture: the second cuts the right-hand piece of the first.
        vm.eraseThrough(Eraser(EraseMode.Area, 4f), listOf(Offset(30f, 0f), Offset(30f, 30f), Offset(70f, 30f), Offset(70f, 0f)))
        settle()
        assertEquals(listOf(1000L, 1001L, 1002L), vm.ids())
        assertEquals(setOf(1000L, 1001L, 1002L), savedIds())

        vm.undo()
        settle()
        assertEquals(listOf(line(1000, 0f)), vm.strokes.value)
        assertEquals(setOf(1000L), savedIds())
        vm.undo() // the next step back is the drawing
        assertEquals(emptyList(), vm.ids())
    }

    @Test fun eraseThatTouchesNothingAddsNoUndoStep() = runTest {
        val vm = viewModel()
        settle()
        vm.eraseThrough(Eraser(EraseMode.Area, 4f), listOf(Offset(30f, 30f)))
        assertFalse(vm.canUndo.value)
    }

    @Test fun cancelledEraseTakesItsErasingBack() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f)))
        vm.addStrokes(listOf(line(2000, y = 50f)))
        settle()

        vm.eraseThrough(Eraser(EraseMode.Area, 4f), listOf(Offset(50f, 0f)), cancelled = true)
        settle()
        assertEquals(listOf(line(1000, 0f), line(2000, 50f)), vm.strokes.value)
        assertEquals(setOf(1000L, 2000L), savedIds())
        vm.undo() // takes back the last drawn stroke, not a phantom erase
        assertEquals(listOf(1000L), vm.ids())
    }

    @Test fun failedEraseWriteSetsSaveFailed() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f)))
        settle()
        dao.failDeletes = true
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), listOf(Offset(50f, 0f)))
        settle()
        assertTrue(vm.saveFailed.value)
    }

    @Test fun highlighterStartsFromItsSettings() = runTest {
        val vm = viewModel()
        settle()
        val highlighter = vm.tools.value.highlighter
        assertEquals(HIGHLIGHTER_COLOURS[0].argb, highlighter.colour)
        assertEquals(HIGHLIGHTER_SIZES[1], highlighter.size)
    }

    @Test fun strokeHandedOverDuringAnEraseKeepsPlacesOnUndo() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f)))
        vm.addStrokes(listOf(line(2000, y = 50f)))

        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(0, Offset(50f, 0f))
        vm.addStrokes(listOf(line(3000, y = 80f))) // a lift lost earlier, handed over mid-erase
        vm.endErase(cancelled = false)
        assertEquals(listOf(2000L, 3000L), vm.ids())

        vm.undo()
        settle()
        assertEquals(listOf(1000L, 2000L, 3000L), vm.ids())

        vm.redo()
        vm.eraseThrough(Eraser(EraseMode.Area, 4f), listOf(Offset(50f, 50f)), cancelled = true)
        assertEquals(listOf(2000L, 3000L), vm.ids())
    }

    @Test fun splitStrokeHandedOverDuringAnEraseKeepsPlacesOnUndo() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f)))

        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(0, Offset(50f, 0f))
        // A stroke across two Pages, its lift lost earlier, handed over mid-erase.
        vm.addStrokes(listOf(line(3000, y = 80f, page = 0), line(3001, y = 80f, page = 1)))
        vm.endErase(cancelled = false)
        assertEquals(listOf(3000L, 3001L), vm.ids())

        vm.undo()
        settle()
        assertEquals(listOf(1000L, 3000L, 3001L), vm.ids())
        assertEquals(setOf(1000L, 3000L, 3001L), savedIds())
    }

    @Test fun eraserThatLeftThePageDoesNotSweepFromWhereItLeft() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 50f)))

        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(0, Offset(50f, 0f))
        vm.eraserOffPage()
        vm.eraseAt(0, Offset(50f, 100f)) // the straight path back would cross the stroke
        vm.endErase(cancelled = false)
        assertEquals(listOf(1000L), vm.ids())
    }

    @Test fun highlighterUndoAndRedoKeepItAHighlighter() = runTest {
        val vm = viewModel()
        settle()
        vm.addStrokes(listOf(line(1000, y = 0f).copy(tool = StrokeTool.Highlighter)))
        vm.undo()
        vm.redo()
        settle()
        assertEquals("highlighter", dao.rows.single().tool)
        assertEquals(StrokeTool.Highlighter, vm.strokes.value.single().tool)
    }

    private val pageSize = Size(200f, 300f)

    private fun pages(vararg index: Int) = index.associateWith { pageSize }

    /** Lines 1000, 2000 and 3000 at y = 0, 50 and 100 on Page 0 (on screen), with the Lasso tool chosen. */
    private fun TestScope.lassoViewModel(): AnnotationViewModel {
        val vm = viewModel()
        settle()
        vm.onVisiblePages(pages(0))
        vm.addStrokes(listOf(line(1000, y = 0f)))
        vm.addStrokes(listOf(line(2000, y = 50f)))
        vm.addStrokes(listOf(line(3000, y = 100f)))
        vm.pickTool(Tool.Lasso)
        settle()
        return vm
    }

    /** A rectangular lasso around the middle line (2000). */
    private val aroundMiddle = listOf(Offset(-10f, 40f), Offset(110f, 40f), Offset(110f, 60f), Offset(-10f, 60f))

    private fun AnnotationViewModel.first(id: Long) = strokes.value.single { it.id == id }.points.first()

    private fun savedFirst(id: Long) = decodeInkPoints(dao.rows.single { it.id == id }.points).first()

    private fun AnnotationViewModel.moveMiddle(by: Offset, cancelled: Boolean = false) {
        beginDrag(DragKind.Move, Offset(50f, 50f), pageSize)
        dragTo(Offset(50f, 50f) + by)
        endDrag(cancelled)
    }

    @Test fun lassoSelectsTheStrokesMostlyInsideIt() = runTest {
        val vm = lassoViewModel()
        vm.addStrokes(listOf(line(4000, y = 50f, page = 1))) // same spot, other Page
        vm.lassoDone(0, aroundMiddle)
        assertEquals(listOf(2000L), vm.selection.value?.ids)

        vm.lassoDone(0, listOf(Offset(150f, 150f), Offset(190f, 150f), Offset(190f, 190f)))
        assertNull(vm.selection.value)
    }

    @Test fun selectFramesTheStrokesInkBox() = runTest {
        val vm = lassoViewModel()
        vm.select(0, listOf(2000L))
        assertEquals(SelectionFrame(Offset(50f, 50f), Size(50.5f, 0.5f), 0f), vm.selection.value?.frame)
    }

    @Test fun moveBakesThePointsInAndKeepsIdsAndOrder() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.beginDrag(DragKind.Move, Offset(50f, 50f), pageSize)
        vm.dragTo(Offset(60f, 70f))
        // While dragging only the preview moves.
        assertEquals(Offset(10f, 20f), vm.selection.value?.preview?.translation)
        assertEquals(0f, vm.first(2000).x)
        vm.endDrag(cancelled = false)
        settle()

        assertEquals(listOf(1000L, 2000L, 3000L), vm.ids())
        assertEquals(InkPoint(10f, 70f, 0.5f, 0), vm.first(2000))
        assertEquals(InkPoint(10f, 70f, 0.5f, 0), savedFirst(2000))
        assertNull(vm.selection.value?.preview)
        assertEquals(Offset(60f, 70f), vm.selection.value?.frame?.center)
    }

    @Test fun undoAndRedoOfAMoveRestoreRowsPointsAndFrame() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.moveMiddle(by = Offset(10f, 20f))
        settle()

        vm.undo()
        settle()
        assertEquals(listOf(1000L, 2000L, 3000L), vm.ids())
        assertEquals(InkPoint(0f, 50f, 0.5f, 0), vm.first(2000))
        assertEquals(InkPoint(0f, 50f, 0.5f, 0), savedFirst(2000))
        assertEquals(listOf(2000L), vm.selection.value?.ids)
        assertEquals(Offset(50f, 50f), vm.selection.value?.frame?.center)

        vm.redo()
        settle()
        assertEquals(InkPoint(10f, 70f, 0.5f, 0), vm.first(2000))
        assertEquals(InkPoint(10f, 70f, 0.5f, 0), savedFirst(2000))
        assertEquals(Offset(60f, 70f), vm.selection.value?.frame?.center)

        // With another tool chosen, undo doesn't bring a selection back.
        vm.pickTool(Tool.Pen)
        vm.undo()
        assertNull(vm.selection.value)
    }

    @Test fun deletedSelectionComesBackInItsPlaceSelected() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.deleteSelection()
        settle()
        assertEquals(listOf(1000L, 3000L), vm.ids())
        assertEquals(setOf(1000L, 3000L), savedIds())
        assertNull(vm.selection.value)

        vm.undo()
        settle()
        assertEquals(listOf(1000L, 2000L, 3000L), vm.ids())
        assertEquals(setOf(1000L, 2000L, 3000L), savedIds())
        assertEquals(listOf(2000L), vm.selection.value?.ids)

        vm.redo()
        settle()
        assertEquals(listOf(1000L, 3000L), vm.ids())
        assertNull(vm.selection.value)
    }

    @Test fun cancelledDragChangesNothingAndAddsNoUndoStep() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.moveMiddle(by = Offset(10f, 20f), cancelled = true)
        settle()
        assertEquals(InkPoint(0f, 50f, 0.5f, 0), vm.first(2000))
        assertNull(vm.selection.value?.preview)

        // The last step is still drawing line 3000.
        vm.undo()
        settle()
        assertEquals(listOf(1000L, 2000L), vm.ids())
        assertEquals(InkPoint(0f, 50f, 0.5f, 0), vm.first(2000))
    }

    @Test fun eraseAndToolSwitchClearTheSelection() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), listOf(Offset(150f, 250f)))
        assertNull(vm.selection.value)

        vm.lassoDone(0, aroundMiddle)
        vm.setTools(vm.tools.value.copy(eraser = Eraser(EraseMode.Area, 20f))) // same tool chosen: kept
        assertEquals(listOf(2000L), vm.selection.value?.ids)
        vm.pickTool(Tool.Pen)
        assertNull(vm.selection.value)
    }

    @Test fun aSelectionEndsWhenItsPageLeavesTheScreen() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.onVisiblePages(pages(0, 1)) // zoom or 2-up: Page 0 still shown
        assertEquals(listOf(2000L), vm.selection.value?.ids)
        vm.onVisiblePages(pages(1, 2))
        assertNull(vm.selection.value)
    }

    @Test fun undoAndRedoDoNotSelectStrokesOnAPageOffScreen() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.moveMiddle(by = Offset(10f, 20f))
        settle()
        vm.onVisiblePages(pages(1))

        vm.undo()
        settle()
        assertEquals(InkPoint(0f, 50f, 0.5f, 0), vm.first(2000))
        assertNull(vm.selection.value)
        vm.redo()
        settle()
        assertEquals(InkPoint(10f, 70f, 0.5f, 0), vm.first(2000))
        assertNull(vm.selection.value)
    }

    @Test fun undoingADeleteKeepsTheTurnedFrame() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        // A quarter turn about the centre (50, 50): from straight above it to straight right of it.
        vm.beginDrag(DragKind.Rotate, Offset(50f, 0f), pageSize)
        vm.dragTo(Offset(100f, 50f))
        vm.endDrag(cancelled = false)
        settle()
        val turned = vm.selection.value?.frame
        assertEquals(90f, turned?.angleDegrees)

        vm.deleteSelection()
        vm.undo()
        settle()
        assertEquals(turned, vm.selection.value?.frame)
    }

    @Test fun resizeGrabbedOffTheCornerDoesNotJump() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        val corner = vm.selection.value!!.frame.corners()[2]
        // Grabbed 5 pt off the corner (the padded frame, the handle's reach); not moved yet.
        vm.beginDrag(DragKind.Resize(2), corner + Offset(5f, 5f), pageSize)
        vm.dragTo(corner + Offset(5f, 5f))
        assertEquals(1f, vm.selection.value!!.preview!!.scale, 0.0001f)
    }

    /** A lasso around 95% of the middle line (2000): it misses x 0 to 5. */
    private val aroundMostOfMiddle = listOf(Offset(5f, 40f), Offset(110f, 40f), Offset(110f, 60f), Offset(5f, 60f))

    @Test fun lassoFollowsTheIncludePartlyEnclosedSetting() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMostOfMiddle)
        assertNull(vm.selection.value)

        vm.setTools(vm.tools.value.copy(includePartlyEnclosed = true))
        vm.lassoDone(0, aroundMostOfMiddle)
        assertEquals(listOf(2000L), vm.selection.value?.ids)
    }

    @Test fun storedIncludePartlyEnclosedSettingIsReadAtOpen() = runTest {
        settingsDao = FakeSettings(mapOf(InkSettings.includePartlyEnclosed.key to "true"))
        val vm = lassoViewModel()
        assertEquals(true, vm.tools.value.includePartlyEnclosed)
        vm.lassoDone(0, aroundMostOfMiddle)
        assertEquals(listOf(2000L), vm.selection.value?.ids)
    }

    @Test fun aTapSelectsTheStrokeUnderItAloneAndATapOnEmptySpaceClears() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, listOf(Offset(-10f, -10f), Offset(110f, -10f), Offset(110f, 110f), Offset(-10f, 110f)))
        assertEquals(listOf(1000L, 2000L, 3000L), vm.selection.value?.ids)

        assertEquals(listOf(2000L), vm.tapOutside(Offset(30f, 51f)))
        assertNull(vm.tapOutside(Offset(30f, 25f)))
    }

    private val crossing = Offset(50f, 200f)

    private fun AnnotationViewModel.tapOutside(at: Offset = crossing): List<Long>? {
        penDownOutside()
        tapAt(0, at, slop = 2f, near = 4f)
        return selection.value?.ids
    }

    private fun AnnotationViewModel.tapInFrame(at: Offset = crossing): List<Long>? {
        beginDrag(DragKind.Move, at, pageSize)
        endDrag(cancelled = true)
        tapAt(0, at, slop = 2f, near = 4f)
        return selection.value?.ids
    }

    private fun AnnotationViewModel.dragCrossing(to: Offset, end: Offset = to) {
        beginDrag(DragKind.Move, crossing, pageSize)
        dragTo(to)
        dragTo(end)
        endDrag(cancelled = false)
    }

    private fun TestScope.overlapping(): AnnotationViewModel {
        val vm = lassoViewModel()
        for (id in listOf(6000L, 4000L, 5000L)) vm.addStrokes(listOf(line(id, y = 200f)))
        settle()
        return vm
    }

    private fun TestScope.onTheSecond(): AnnotationViewModel = overlapping().also {
        assertEquals(listOf(5000L), it.tapOutside())
        assertEquals(listOf(4000L), it.tapInFrame())
    }

    @Test fun tapsOnOverlappingStrokesGoDownInDrawingOrderAndWrapWithNoStep() = runTest {
        val vm = onTheSecond()
        assertEquals(listOf(6000L), vm.tapInFrame())
        assertEquals(listOf(5000L), vm.tapInFrame())
        assertEquals(listOf(4000L), vm.tapInFrame())
        vm.undo()
        assertEquals(listOf(1000L, 2000L, 3000L, 6000L, 4000L), vm.ids(), "the last step is still the last stroke drawn")
    }

    @Test fun aSecondTapNearbyOffTheFrameContinuesTheCycleAndOneFurtherOffRestartsIt() = runTest {
        val vm = onTheSecond()
        assertEquals(listOf(6000L), vm.tapOutside(crossing + Offset(4f, 0f)))
        assertEquals(listOf(5000L), vm.tapOutside(crossing + Offset(8.1f, 0f)))
        assertEquals(listOf(4000L), vm.tapOutside(crossing + Offset(8.1f, 0f)))
        assertEquals(listOf(5000L), vm.tapOutside(crossing + Offset(20f, 0f)))
    }

    @Test fun aTapOnATurnedSingleStrokeKeepsItsFrame() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.beginDrag(DragKind.Rotate, Offset(50f, 0f), pageSize)
        vm.dragTo(Offset(100f, 50f))
        vm.endDrag(cancelled = false)
        val turned = vm.selection.value
        assertEquals(90f, turned?.frame?.angleDegrees)
        repeat(2) { vm.tapInFrame(Offset(50f, 70f)) }
        assertEquals(turned, vm.selection.value)
    }

    @Test fun aTapOnNothingInsideASingleFrameKeepsTheSelection() = runTest {
        val vm = onTheSecond()
        val before = vm.selection.value
        vm.tapInFrame(Offset(50f, 250f))
        assertEquals(before, vm.selection.value)
        assertEquals(listOf(5000L), vm.tapInFrame())
    }

    @Test fun aTapInsideAMultipleSelectionChangesNothing() = runTest {
        val vm = overlapping()
        vm.lassoDone(0, listOf(Offset(-10f, 190f), Offset(110f, 190f), Offset(110f, 210f), Offset(-10f, 210f)))
        val before = vm.selection.value
        assertEquals(3, before?.ids?.size)
        repeat(2) { vm.tapInFrame() }
        assertEquals(before, vm.selection.value)
    }

    @Test fun anyOtherChangeRestartsTheInkCycle() = runTest {
        val resets = mapOf<String, (AnnotationViewModel) -> Unit>(
            "move" to { it.dragCrossing(crossing + Offset(1f, 0f)) },
            "drag back to where it began" to { it.dragCrossing(crossing + Offset(20f, 0f), crossing) },
            "undo" to {
                it.dragCrossing(crossing + Offset(1f, 0f))
                it.tapOutside()
                it.tapInFrame()
                it.undo()
            },
            "redo" to {
                it.dragCrossing(crossing + Offset(1f, 0f))
                it.undo()
                it.tapOutside()
                it.tapInFrame()
                it.redo()
            },
            "lasso" to { it.lassoDone(0, listOf(Offset(150f, 250f), Offset(190f, 250f), Offset(190f, 290f))) },
            "finger tap" to { it.onFingerTap() },
            "page turn" to { it.onVisiblePages(pages(0, 1)) },
            "target change" to {
                it.setTarget(Target.Symbols)
                it.setTarget(Target.Ink)
            },
        )
        for ((name, reset) in resets) {
            ink = null
            dao.rows.clear()
            val vm = onTheSecond()
            reset(vm)
            settle()
            assertEquals(listOf(5000L), vm.tapOutside(), name)
        }
    }

    @Test fun aPasteAndADeleteRestartTheInkCycle() = runTest {
        val vm = onTheSecond()
        vm.copySelection()
        vm.paste()
        assertEquals(listOf(5000L), vm.tapOutside())
        assertEquals(listOf(4000L), vm.tapInFrame())
        vm.deleteSelection()
        assertEquals(listOf(5000L), vm.tapOutside())
    }

    @Test fun aCancelledOrLostLiftNeverCyclesInk() = runTest {
        val vm = onTheSecond()
        vm.beginDrag(DragKind.Move, crossing, pageSize)
        vm.endDrag(cancelled = true)
        assertEquals(listOf(4000L), vm.selection.value?.ids, "cancelled")
        vm.beginDrag(DragKind.Move, crossing, pageSize)
        vm.endDrag(cancelled = false)
        assertEquals(listOf(4000L), vm.selection.value?.ids, "lost")
        assertEquals(listOf(6000L), vm.tapInFrame())
    }

    @Test fun anInkSelectionClearedDuringThePressPicksNothing() = runTest {
        val vm = onTheSecond()
        vm.beginDrag(DragKind.Move, crossing, pageSize)
        vm.deleteSelection()
        vm.endDrag(cancelled = true)
        vm.tapAt(0, crossing, slop = 2f, near = 4f)
        assertNull(vm.selection.value)
    }

    @Test fun anInkPenDownOutsideEndsAnEditSelectionToo() = runTest {
        val vm = withSymbol()
        vm.pick(Tool.Lasso, Target.Symbols)
        vm.editDown(Offset(50f, 200f))
        vm.edit.penUp(Offset(50f, 200f), moved = false, cancelled = false)
        assertEquals(1, vm.editSelection.value?.ids?.size)
        vm.penDownOutside()
        assertNull(vm.editSelection.value)
    }

    @Test fun undoingADrawnStrokeClearsTheSelection() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.undo()
        assertEquals(listOf(1000L, 2000L), vm.ids())
        assertNull(vm.selection.value)
    }

    // Lasso copy and paste.

    private fun AnnotationViewModel.copyMiddle() {
        lassoDone(0, aroundMiddle)
        copySelection()
    }

    private fun AnnotationViewModel.firstOf(id: Long) = strokes.value.single { it.id == id }.points.first()

    @Test fun pasteAddsCopiesWithNewIdsOnTopAndSelectsThem() = runTest {
        val vm = lassoViewModel()
        vm.copyMiddle()
        vm.paste()
        settle()
        assertEquals(listOf(1000L, 2000L, 3000L, 1_000_000L), vm.ids())
        assertEquals(setOf(1000L, 2000L, 3000L, 1_000_000L), savedIds())
        assertEquals(InkPoint(12f, 62f, 0.5f, 0), vm.firstOf(1_000_000L))
        assertEquals(0, vm.strokes.value.last().pageIndex)
        assertEquals(listOf(1_000_000L), vm.selection.value?.ids)
        assertEquals(Offset(62f, 62f), vm.selection.value?.frame?.center)
    }

    @Test fun undoRemovesAPasteAndRedoBringsItBackSelected() = runTest {
        val vm = lassoViewModel()
        vm.copyMiddle()
        vm.paste()
        vm.undo()
        settle()
        assertEquals(listOf(1000L, 2000L, 3000L), vm.ids())
        assertEquals(setOf(1000L, 2000L, 3000L), savedIds())
        assertNull(vm.selection.value)

        vm.redo()
        settle()
        assertEquals(listOf(1000L, 2000L, 3000L, 1_000_000L), vm.ids())
        assertEquals(setOf(1000L, 2000L, 3000L, 1_000_000L), savedIds())
        assertEquals(listOf(1_000_000L), vm.selection.value?.ids)
    }

    @Test fun pasteWorksWithNothingSelectedAndAfterAToolSwitch() = runTest {
        val vm = lassoViewModel()
        assertFalse(vm.canPaste.value)
        vm.paste()
        assertEquals(3, vm.strokes.value.size)

        vm.copyMiddle()
        assertTrue(vm.canPaste.value)
        vm.pickTool(Tool.Pen)
        vm.pickTool(Tool.Lasso)
        assertNull(vm.selection.value)
        vm.paste()
        assertEquals(4, vm.strokes.value.size)
        assertEquals(listOf(1_000_000L), vm.selection.value?.ids)
    }

    @Test fun copyIsNotAnUndoStep() = runTest {
        val vm = lassoViewModel()
        vm.copyMiddle()
        vm.undo()
        assertEquals(listOf(1000L, 2000L), vm.ids())
    }

    @Test fun pasteGoesToTheLastPenPageIfShownElseTheFirstShownPage() = runTest {
        val vm = lassoViewModel()
        vm.onVisiblePages(pages(0, 1))
        vm.copyMiddle()
        vm.onPenDown(1)
        vm.paste()
        assertEquals(1, vm.strokes.value.last().pageIndex)
        assertEquals(InkPoint(0.5f, 50f, 0.5f, 0), vm.firstOf(1_000_000L)) // other Page: no offset, only nudged in (the line's edge was 0.5 off the Page)

        vm.onVisiblePages(pages(2, 3)) // a page turn: Page 1 is gone
        vm.paste()
        assertEquals(2, vm.strokes.value.last().pageIndex)
    }

    @Test fun secondPasteOnTheSourcePageStepsFurtherAndANewCopyResetsIt() = runTest {
        val vm = lassoViewModel()
        vm.copyMiddle()
        vm.paste()
        vm.paste()
        assertEquals(InkPoint(24f, 74f, 0.5f, 0), vm.firstOf(1_000_001L))

        vm.lassoDone(0, aroundMiddle)
        vm.copySelection()
        vm.paste()
        assertEquals(InkPoint(12f, 62f, 0.5f, 0), vm.firstOf(1_000_002L))
    }

    @Test fun undoingAPasteStepsTheOffsetBackAndRedoForward() = runTest {
        val vm = lassoViewModel()
        vm.copyMiddle()
        vm.paste()
        vm.undo()
        vm.paste() // lands where the undone paste did
        assertEquals(InkPoint(12f, 62f, 0.5f, 0), vm.firstOf(1_000_001L))
        vm.undo()
        vm.redo()
        vm.paste() // the redone paste stands again, so this one is further
        assertEquals(InkPoint(24f, 74f, 0.5f, 0), vm.firstOf(1_000_002L))
    }

    private fun AnnotationViewModel.pick(tool: Tool, target: Target) {
        pickTool(if (target == Target.Ink) Tool.Pen else Tool.Symbol)
        pickTool(tool)
        assertEquals(ToolState(tool, target), toolState.value)
    }

    private fun AnnotationViewModel.editDown(at: Offset, hit: FrameHit = FrameHit.Outside) = edit.penDown(0, at, pageSize, 2f, hit)

    private fun AnnotationViewModel.editDrag(from: Offset, to: Offset, hit: FrameHit = FrameHit.Outside) {
        editDown(from, hit)
        edit.dragTo(to)
        edit.penUp(to, moved = true, cancelled = false)
    }

    private fun TestScope.withSymbol(): AnnotationViewModel {
        val vm = lassoViewModel()
        vm.pickTool(Tool.Symbol)
        vm.editDown(Offset(50f, 200f))
        vm.edit.penUp(Offset(50f, 200f), moved = false, cancelled = false)
        settle()
        assertEquals(1, vm.editSelection.value?.ids?.size)
        return vm
    }

    private val states = listOf(
        ToolState(Tool.Pen, Target.Ink), ToolState(Tool.Highlighter, Target.Ink),
        ToolState(Tool.Symbol, Target.Symbols), ToolState(Tool.Cover, Target.Symbols),
        ToolState(Tool.Eraser, Target.Ink), ToolState(Tool.Eraser, Target.Symbols),
        ToolState(Tool.Lasso, Target.Ink), ToolState(Tool.Lasso, Target.Symbols),
    )

    @Test fun aToolOrTargetChangeClearsTheInkSelection() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.pickTool(Tool.Lasso)
        vm.setTarget(Target.Ink)
        assertEquals(listOf(2000L), vm.selection.value?.ids, "no change keeps it")
        vm.setTarget(Target.Symbols)
        assertNull(vm.selection.value)
        assertEquals(ToolState(Tool.Lasso, Target.Symbols), vm.toolState.value)
        vm.setTarget(Target.Ink)
        vm.lassoDone(0, aroundMiddle)
        vm.pickTool(Tool.Eraser)
        assertNull(vm.selection.value)
        assertEquals(ToolState(Tool.Eraser, Target.Ink), vm.toolState.value)
    }

    @Test fun aToolOrTargetChangeClearsTheEditSelection() = runTest {
        val vm = withSymbol()
        vm.pickTool(Tool.Symbol)
        assertEquals(1, vm.editSelection.value?.ids?.size, "no change keeps it")
        vm.pickTool(Tool.Lasso)
        assertNull(vm.editSelection.value)
        vm.editDown(Offset(50f, 200f))
        vm.edit.penUp(Offset(50f, 200f), moved = false, cancelled = false)
        assertEquals(1, vm.editSelection.value?.ids?.size)
        vm.setTarget(Target.Ink)
        assertNull(vm.editSelection.value)
    }

    @Test fun tappingTheSelectedLassoStepsTheTargetAndClearsTheSelection() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        assertEquals(listOf(2000L), vm.selection.value?.ids)
        vm.tapTool(Tool.Lasso)
        assertEquals(ToolState(Tool.Lasso, Target.Symbols), vm.toolState.value)
        assertNull(vm.selection.value)
        vm.tapTool(Tool.Eraser)
        assertEquals(ToolState(Tool.Eraser, Target.Symbols), vm.toolState.value, "not selected before: only picked")
        vm.tapTool(Tool.Eraser)
        assertEquals(ToolState(Tool.Eraser, Target.All), vm.toolState.value)
        vm.tapTool(Tool.Eraser)
        assertEquals(ToolState(Tool.Eraser, Target.Ink), vm.toolState.value)
    }

    @Test fun setTargetIsIgnoredWithADrawingTool() = runTest {
        val vm = viewModel()
        for (tool in listOf(Tool.Pen, Tool.Highlighter, Tool.Symbol, Tool.Cover, Tool.Text)) {
            vm.pickTool(tool)
            val before = vm.toolState.value
            Target.entries.forEach(vm::setTarget)
            assertEquals(before, vm.toolState.value)
        }
    }

    @Test fun pickingAToolSavesNoSettingAndLeavesTheInkToolsAlone() = runTest {
        val vm = viewModel()
        settle()
        val before = vm.tools.value
        Tool.entries.forEach(vm::pickTool)
        settle()
        assertEquals(before, vm.tools.value)
        assertTrue(settingsDao.saved.isEmpty())
    }

    private fun InkTools.changed(tool: Tool) = withColourAdded(tool, 0xFF6D4C41.toInt()).withPreset(tool, 1, 0.5f)

    @Test fun changingAColourOrSizeKeepsTheToolAndTheInkSelection() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        for (tool in listOf(Tool.Pen, Tool.Highlighter, Tool.Eraser)) {
            val changed = vm.tools.value.changed(tool)
            vm.setTools(changed, save = false)
            vm.setTools(changed)
            assertEquals(changed, vm.tools.value)
            assertEquals(ToolState(Tool.Lasso, Target.Ink), vm.toolState.value)
            assertEquals(listOf(2000L), vm.selection.value?.ids)
        }
    }

    @Test fun changingAColourOrSizeKeepsTheToolAndTheSymbolSelection() = runTest {
        val vm = withSymbol()
        val selected = vm.editSelection.value
        vm.setTools(vm.tools.value.changed(Tool.Pen))
        assertEquals(ToolState(Tool.Symbol, Target.Symbols), vm.toolState.value)
        assertEquals(selected, vm.editSelection.value)
    }

    @Test fun anInkStepReselectsOnlyWithTheLassoWhateverTheTarget() = runTest {
        val vm = lassoViewModel()
        vm.lassoDone(0, aroundMiddle)
        vm.moveMiddle(by = Offset(10f, 20f))
        for (state in states) {
            vm.pick(state.tool, state.target)
            val expected = if (state.tool == Tool.Lasso) listOf(2000L) else null
            vm.undo()
            assertEquals(expected, vm.selection.value?.ids, "undo, $state")
            vm.redo()
            assertEquals(expected, vm.selection.value?.ids, "redo, $state")
            assertNull(vm.editSelection.value)
        }
    }

    @Test fun undoOfASideButtonEraseSelectsTheStrokesOnlyWithTheLassoAndIsAMisfitOnSymbols() = runTest {
        val vm = lassoViewModel()
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), listOf(Offset(50f, 40f), Offset(50f, 110f)))
        assertEquals(listOf(1000L), vm.ids())
        assertNull(vm.selection.value)
        for (state in states) {
            vm.pick(state.tool, state.target)
            val lasso = state.tool == Tool.Lasso
            vm.undo()
            assertEquals(listOf(1000L, 2000L, 3000L), vm.ids())
            assertEquals(if (lasso) listOf(2000L, 3000L) else null, vm.selection.value?.ids, "undo, $state")
            if (lasso) assertEquals(SelectionFrame.around(vm.strokes.value.drop(1)), vm.selection.value?.frame)
            assertEquals(if (lasso && state.target == Target.Symbols) Misfit.Ink else null, vm.misfit.current, "undo, $state")
            vm.redo()
            assertEquals(listOf(1000L), vm.ids())
            assertNull(vm.selection.value, "redo, $state")
        }
    }

    @Test fun redoOfAnAreaEraseSelectsThePieces() = runTest {
        val vm = lassoViewModel()
        vm.eraseThrough(Eraser(EraseMode.Area, 10f), listOf(Offset(50f, 50f)))
        val pieces = vm.ids() - listOf(1000L, 3000L)
        assertEquals(2, pieces.size)
        vm.undo()
        assertEquals(listOf(2000L), vm.selection.value?.ids)
        vm.redo()
        assertEquals(pieces.toSet(), vm.selection.value?.ids?.toSet())
    }

    @Test fun redoOfADrawSelectsTheStrokeOnlyWithTheLasso() = runTest {
        val vm = lassoViewModel()
        for (state in states) {
            vm.pick(state.tool, state.target)
            vm.undo()
            assertNull(vm.selection.value, "undo, $state")
            vm.redo()
            assertEquals(if (state.tool == Tool.Lasso) listOf(3000L) else null, vm.selection.value?.ids, "redo, $state")
        }
    }

    @Test fun drawingAndACancelledEraseSelectNothingWithTheLasso() = runTest {
        val vm = lassoViewModel()
        vm.addStrokes(listOf(line(4000, y = 150f)))
        assertNull(vm.selection.value)
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), listOf(Offset(50f, 50f)), cancelled = true)
        assertEquals(listOf(1000L, 2000L, 3000L, 4000L), vm.ids())
        assertNull(vm.selection.value)
    }

    @Test fun aStrokeSplitOverTwoPagesIsNotSelectedByUndoOrRedo() = runTest {
        val vm = lassoViewModel()
        vm.onVisiblePages(pages(0, 1))
        vm.addStrokes(listOf(line(4000, y = 150f), line(5000, y = 150f, page = 1)))
        vm.undo()
        vm.redo()
        assertEquals(listOf(1000L, 2000L, 3000L, 4000L, 5000L), vm.ids())
        assertNull(vm.selection.value)
        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(0, Offset(50f, 150f))
        vm.eraserOffPage()
        vm.eraseAt(1, Offset(50f, 150f))
        vm.endErase(cancelled = false)
        assertEquals(listOf(1000L, 2000L, 3000L), vm.ids())
        vm.undo()
        assertEquals(5, vm.ids().size)
        assertNull(vm.selection.value)
    }

    @Test fun aSymbolStepReselectsWithTheLassoWhateverTheTargetAndWithTheSymbolTool() = runTest {
        val vm = withSymbol()
        val ids = vm.editSelection.value?.ids
        vm.editDrag(Offset(50f, 200f), Offset(80f, 200f), FrameHit.Inside)
        for (state in states) {
            vm.pick(state.tool, state.target)
            val expected = if (state.tool == Tool.Lasso || state.tool == Tool.Symbol) ids else null
            vm.undo()
            assertEquals(50f, vm.symbols.value.single().x)
            assertEquals(expected, vm.editSelection.value?.ids, "undo, $state")
            vm.redo()
            assertEquals(expected, vm.editSelection.value?.ids, "redo, $state")
            assertNull(vm.selection.value)
        }
    }

    @Test fun aCoverStepReselectsWithTheLassoWhateverTheTargetAndWithTheCoverTool() = runTest {
        val vm = lassoViewModel()
        vm.pickTool(Tool.Cover)
        vm.editDrag(Offset(50f, 200f), Offset(90f, 240f))
        settle()
        val ids = vm.covers.value.mapTo(LinkedHashSet()) { it.id }
        assertEquals(1, ids.size)
        vm.deleteSelection()
        for (state in states) {
            vm.pick(state.tool, state.target)
            vm.undo()
            assertEquals(1, vm.covers.value.size)
            val expected = if (state.tool == Tool.Lasso || state.tool == Tool.Cover) ids else null
            assertEquals(expected, vm.editSelection.value?.coverIds, "undo, $state")
            vm.redo()
            assertTrue(vm.covers.value.isEmpty())
        }
    }

    @Test fun aStepOnAPageOffScreenSelectsNothingWhateverTheTarget() = runTest {
        val vm = withSymbol()
        vm.editDrag(Offset(50f, 200f), Offset(80f, 200f), FrameHit.Inside)
        vm.pick(Tool.Lasso, Target.Ink)
        vm.lassoDone(0, aroundMiddle)
        vm.moveMiddle(by = Offset(10f, 20f))
        vm.onVisiblePages(pages(1))
        vm.setTarget(Target.Symbols)
        vm.undo()
        assertNull(vm.selection.value)
        vm.setTarget(Target.Ink)
        vm.undo()
        assertNull(vm.editSelection.value)
        assertEquals(50f, vm.symbols.value.single().x)
    }

    @Test fun pasteWithTargetSymbolsGoesToTheEditPenDownsPageAndEndsTheEditSelection() = runTest {
        val vm = lassoViewModel()
        vm.onVisiblePages(pages(0, 1))
        vm.copyMiddle()
        vm.onPenDown(0)
        vm.pickTool(Tool.Symbol)
        vm.onPenDown(1)
        vm.edit.penDown(1, Offset(50f, 200f), pageSize, 2f, FrameHit.Outside)
        vm.edit.penUp(Offset(50f, 200f), moved = false, cancelled = false)
        vm.pickTool(Tool.Lasso)
        vm.undo()
        vm.redo()
        assertEquals(1, vm.editSelection.value?.ids?.size)
        vm.paste()
        assertEquals(1, vm.strokes.value.last().pageIndex)
        assertEquals(listOf(vm.strokes.value.last().id), vm.selection.value?.ids)
        assertNull(vm.editSelection.value)
        vm.deleteSelection()
        vm.undo()
        assertEquals(4, vm.strokes.value.size, "Delete was one step, on the paste alone")
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun aToolChangeDuringAPlacementOrADragLeavesNoStep() = runTest {
        val vm = withSymbol()
        vm.editDown(Offset(150f, 250f))
        vm.pickTool(Tool.Pen)
        vm.edit.penUp(Offset(150f, 250f), moved = true, cancelled = false)
        assertEquals(1, vm.symbols.value.size)

        vm.pickTool(Tool.Lasso)
        vm.setTarget(Target.Symbols)
        vm.editDown(Offset(50f, 200f))
        vm.edit.dragTo(Offset(80f, 200f))
        vm.setTarget(Target.Ink)
        vm.edit.penUp(Offset(80f, 200f), moved = true, cancelled = false)
        assertEquals(50f, vm.symbols.value.single().x)

        vm.lassoDone(0, aroundMiddle)
        vm.beginDrag(DragKind.Move, Offset(50f, 50f), pageSize)
        vm.dragTo(Offset(60f, 70f))
        vm.pickTool(Tool.Pen)
        vm.endDrag(cancelled = false)
        assertEquals(InkPoint(0f, 50f, 0.5f, 0), vm.first(2000))

        vm.undo()
        assertTrue(vm.symbols.value.isEmpty(), "the last step is still the first placement")
        assertEquals(3, vm.strokes.value.size)
    }

    @Test fun pasteWaitsForADragInProgress() = runTest {
        val vm = lassoViewModel()
        vm.copyMiddle()
        vm.beginDrag(DragKind.Move, Offset(50f, 50f), pageSize)
        vm.paste()
        assertEquals(3, vm.strokes.value.size)
        vm.endDrag(cancelled = true)
        vm.paste()
        assertEquals(4, vm.strokes.value.size)
    }

    private val acrossAll = listOf(Offset(0f, 200f), Offset(199f, 200f))

    private fun TestScope.allOnOneLine(): AnnotationViewModel {
        symbolDao.textBoxRows += TextBoxRow(9L, sheetId, 0, 150f, 195f, null, "dolce", true, 9f, 0xFF000000.toInt(), null)
        val vm = viewModel()
        settle()
        vm.onVisiblePages(pages(0))
        vm.pickTool(Tool.Cover)
        vm.editDrag(Offset(110f, 190f), Offset(140f, 210f))
        vm.pickTool(Tool.Symbol)
        vm.editDown(Offset(50f, 200f))
        vm.edit.penUp(Offset(50f, 200f), moved = false, cancelled = false)
        settle()
        vm.addStrokes(listOf(line(4000, y = 200f)))
        vm.pickTool(Tool.Eraser)
        vm.setTarget(Target.All)
        settle()
        assertEquals(1, vm.symbols.value.size)
        assertEquals(1, vm.covers.value.size)
        assertEquals(1, vm.text.boxes.value.size)
        return vm
    }

    private fun AnnotationViewModel.assertCoverAndTextBoxStay() {
        assertEquals(1, covers.value.size)
        assertEquals(1, text.boxes.value.size)
    }

    @Test fun theEraserOnAllTakesInkAndSymbolsAsOneStep() = runTest {
        val vm = allOnOneLine()
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), acrossAll)
        settle()
        assertEquals(emptyList(), vm.ids())
        assertTrue(vm.symbols.value.isEmpty())
        assertTrue(4000L !in savedIds())
        assertTrue(symbolDao.rows.isEmpty())
        vm.assertCoverAndTextBoxStay()

        vm.undo()
        settle()
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size)
        assertEquals(1, symbolDao.rows.size)

        vm.redo()
        assertEquals(emptyList(), vm.ids())
        assertTrue(vm.symbols.value.isEmpty())
        vm.assertCoverAndTextBoxStay()
    }

    @Test fun theAreaEraserOnAllCutsTheStrokeAndTakesTheSymbolWhole() = runTest {
        val vm = allOnOneLine()
        vm.eraseThrough(Eraser(EraseMode.Area, 4f), listOf(Offset(50f, 195f), Offset(50f, 205f)))
        assertEquals(listOf(4000L, 4001L), vm.ids(), "the first piece keeps the stroke's id")
        assertTrue(vm.strokes.value.first().points.size < 101)
        assertTrue(vm.symbols.value.isEmpty())

        vm.undo()
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(101, vm.strokes.value.single().points.size)
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun anEraseOnAllThatTakesOnlyInkIsUndoneAlone() = runTest {
        val vm = allOnOneLine()
        vm.addStrokes(listOf(line(5000, y = 100f)))
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), listOf(Offset(0f, 100f), Offset(199f, 100f)))
        assertEquals(listOf(4000L), vm.ids())

        vm.undo()
        assertEquals(listOf(4000L, 5000L), vm.ids())
        vm.undo()
        assertEquals(listOf(4000L), vm.ids(), "the next undo is the stroke's drawing")
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun aCancelledEraseOnAllPutsBothBackAndRecordsNothing() = runTest {
        val vm = allOnOneLine()
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), acrossAll, cancelled = true)
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size)

        vm.undo()
        assertEquals(emptyList(), vm.ids(), "the last step is still the stroke's drawing")
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun theEraserOnInkLeavesTheSymbol() = runTest {
        val vm = allOnOneLine()
        vm.setTarget(Target.Ink)
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), acrossAll)
        assertEquals(emptyList(), vm.ids())
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun noEraseStartsWhileAGroupIsOpen() = runTest {
        val vm = allOnOneLine()
        val group = vm.history.openGroup()
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), acrossAll)
        group.close()
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size)
        assertFalse(vm.canRedo.value)
        vm.undo()
        assertEquals(emptyList(), vm.ids(), "the last step is still the stroke's drawing")
    }

    @Test fun undoWaitsForAnEraseOnAllThatTookOnlyASymbol() = runTest {
        val vm = allOnOneLine()
        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(0, Offset(50f, 220f))
        vm.eraseAt(0, Offset(50f, 203f))
        assertTrue(vm.symbols.value.isEmpty())
        vm.undo()
        assertEquals(listOf(4000L), vm.ids(), "undo waits for the lift")
        vm.endErase(cancelled = false)
        vm.undo()
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun theSideButtonWithThePenOnAllErasesBoth() = runTest {
        val vm = allOnOneLine()
        vm.pickTool(Tool.Pen)
        assertEquals(ToolState(Tool.Pen, Target.All), vm.toolState.value)
        vm.eraseThrough(Eraser(EraseMode.Stroke, 4f), acrossAll)
        assertEquals(emptyList(), vm.ids())
        assertTrue(vm.symbols.value.isEmpty())

        vm.undo()
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size)
    }

    private val belowTheLine = Offset(50f, 225f)

    private fun AnnotationViewModel.sideButtonEdit(tool: Tool, at: Offset) {
        pickTool(tool)
        setTools(tools.value.copy(eraser = Eraser(EraseMode.Stroke, 60f)), save = false)
        edit.beginErase()
        edit.eraseAt(0, at, 0.5f)
        edit.endErase(cancelled = false)
    }

    @Test fun theSideButtonWithTheSymbolToolOnAllErasesBothWithTheEraserRadius() = runTest {
        val vm = allOnOneLine()
        vm.sideButtonEdit(Tool.Symbol, belowTheLine)
        settle()
        assertEquals(emptyList(), vm.ids())
        assertTrue(vm.symbols.value.isEmpty())
        assertTrue(symbolDao.rows.isEmpty())
        vm.assertCoverAndTextBoxStay()

        vm.undo()
        settle()
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size)
        assertEquals(1, symbolDao.rows.size)
    }

    @Test fun theSideButtonWithTheCoverToolOnAllErasesBoth() = runTest {
        val vm = allOnOneLine()
        vm.sideButtonEdit(Tool.Cover, belowTheLine)
        assertEquals(emptyList(), vm.ids())
        assertTrue(vm.symbols.value.isEmpty())
        vm.assertCoverAndTextBoxStay()
        vm.undo()
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun theSideButtonOnAllClearsTheEditSelection() = runTest {
        val vm = allOnOneLine()
        vm.pickTool(Tool.Symbol)
        vm.editDown(Offset(50f, 200f))
        vm.edit.penUp(Offset(50f, 200f), moved = false, cancelled = false)
        assertNotNull(vm.editSelection.value)
        vm.sideButtonEdit(Tool.Symbol, Offset(150f, 100f))
        assertNull(vm.editSelection.value)
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun theSideButtonOnSymbolsErasesOnlySymbolsWithThePassedReach() = runTest {
        val vm = allOnOneLine()
        vm.setTarget(Target.Symbols)
        vm.sideButtonEdit(Tool.Symbol, belowTheLine)
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size, "the eraser's radius is not used on Symbols")

        vm.edit.beginErase()
        vm.edit.eraseAt(0, Offset(50f, 200f), 0.5f)
        vm.edit.endErase(cancelled = false)
        assertEquals(listOf(4000L), vm.ids())
        assertTrue(vm.symbols.value.isEmpty())
    }

    @Test fun theTextToolOnAllIsNotAnAllTarget() = runTest {
        val vm = allOnOneLine()
        vm.pickTool(Tool.Text)
        assertEquals(Target.All, vm.toolState.value.target)
        assertFalse(vm.toolState.value.allTarget)
        vm.sideButtonEdit(Tool.Text, belowTheLine)
        assertEquals(listOf(4000L), vm.ids())
        assertEquals(1, vm.symbols.value.size)
    }

    @Test fun theTargetIsReadOnceAtTheEditErasesStart() = runTest {
        val vm = allOnOneLine()
        vm.pickTool(Tool.Symbol)
        vm.setTools(vm.tools.value.copy(eraser = Eraser(EraseMode.Stroke, 60f)), save = false)
        vm.edit.beginErase()
        vm.pickTool(Tool.Text)
        assertFalse(vm.toolState.value.allTarget)
        vm.edit.eraseAt(0, belowTheLine, 0.5f)
        vm.edit.endErase(cancelled = false)
        assertEquals(emptyList(), vm.ids())
        assertTrue(vm.symbols.value.isEmpty())
    }
}
