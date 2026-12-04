package com.violinsheet.feature.annotation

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
import com.violinsheet.core.data.symbol.CoverRow
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.data.text.TextBoxRow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.violinsheet.core.ink.EraseMode
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.FRAME_MIN_SIDE
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.InkPoint
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.StrokeTool
import com.violinsheet.feature.annotation.edit.EDIT_FRAME_GAP
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.noScales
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

@OptIn(ExperimentalCoroutinesApi::class)
class AllTargetTest {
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

    private val symbolDao = FakeSymbolDao()
    private var nextId = 5000L
    private val pageSize = Size(200f, 300f)
    private val cream = 0xFFF3EBD8.toInt()
    private val onSymbol = Offset(150f, 200f)
    private val onCover = Offset(40f, 200f)
    private val aroundAll = box(-10f, 30f, 190f, 240f)
    private val unseen = 10L

    private fun box(l: Float, t: Float, r: Float, b: Float) = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_500)
        runCurrent()
    }

    private fun line(id: Long, y: Float, page: Int = 0) =
        InkStroke(id, page, 0xFF000000.toInt(), 1f, List(101) { InkPoint(it.toFloat(), y, 0.5f, it.toLong()) }, StrokeTool.Pen)

    private fun symbol(id: Long, at: Offset, page: Int = 0) =
        SymbolRow(id, 7, page, "fingering.1", at.x, at.y, 1f, 0xFF000000.toInt(), null, null, null)

    private fun textBox(id: Long, at: Offset, page: Int = 0) =
        TextBoxRow(id, 7, page, at.x, at.y, null, "dolce", false, 9f, 0xFF000000.toInt(), null)

    private fun TestScope.viewModel(target: Target = Target.All): AnnotationViewModel {
        symbolDao.coverRows += CoverRow(1, 7, 0, 20f, 180f, 60f, 220f, cream)
        symbolDao.rows += symbol(3, onSymbol)
        symbolDao.textBoxRows += textBox(9, Offset(100f, 100f))
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    7, InkRepository(FakeInkDao(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                    samplePaper = { _, _, _ -> cream },
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.text.lasso.shown = { box -> if (box.id == unseen) null else Rect(box.x, box.y, box.x + 40f, box.y + 20f) }
        vm.addStrokes(listOf(line(1000, 50f)))
        vm.pickTool(Tool.Lasso)
        vm.setTarget(target)
        return vm
    }

    private fun AnnotationViewModel.picked() = listOf(
        selection.value?.ids.orEmpty().toSet(), editSelection.value?.ids.orEmpty(), editSelection.value?.coverIds.orEmpty(),
        text.lasso.ids.value,
    )

    private fun AnnotationViewModel.tap(at: Offset) {
        penDownOutside()
        tapAt(0, at, 4f, 8f)
    }

    @Test fun aLoopOnAllSelectsEveryKindItEnclosesAndASecondLoopReplacesIt() = runTest {
        val vm = viewModel()
        vm.lassoDone(0, aroundAll)
        assertEquals(listOf(setOf(1000L), setOf(3L), setOf(1L), setOf(9L)), vm.picked())
        vm.lassoDone(0, box(90f, 90f, 150f, 130f))
        assertEquals(listOf(emptySet(), emptySet(), emptySet(), setOf(9L)), vm.picked())
        assertNull(vm.selection.value)
        assertNull(vm.editSelection.value)
    }

    @Test fun anEditLoopOnAllSelectsEveryKindToo() = runTest {
        val vm = viewModel()
        vm.edit.loopDone(0, aroundAll)
        assertEquals(listOf(setOf(1000L), setOf(3L), setOf(1L), setOf(9L)), vm.picked())
    }

    @Test fun aLoopCuttingThroughATextBoxLeavesItOut() = runTest {
        val vm = viewModel()
        vm.lassoDone(0, box(90f, 90f, 120f, 130f))
        assertTrue(vm.text.lasso.ids.value.isEmpty())
    }

    @Test fun partlyEnclosedTakesHalfAStrokeButNotHalfASymbol() = runTest {
        val vm = viewModel()
        vm.setTools(vm.tools.value.copy(includePartlyEnclosed = true))
        vm.lassoDone(0, box(-10f, 40f, 60f, 60f))
        assertEquals(listOf(1000L), vm.selection.value?.ids)
        vm.lassoDone(0, box(130f, 180f, 150f, 220f))
        assertNull(vm.editSelection.value)
    }

    @Test fun aLoopStartingOnACoverAndGoingAroundItSelectsIt() = runTest {
        val vm = viewModel()
        val around = listOf(
            Offset(40f, 200f), Offset(40f, 170f), Offset(70f, 170f), Offset(70f, 230f), Offset(10f, 230f), Offset(10f, 175f), Offset(35f, 170f),
        )
        vm.lassoDone(0, around)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
    }

    @Test fun aLoopOnOnePageNeverSelectsAnotherPagesItems() = runTest {
        symbolDao.rows += symbol(4, onSymbol, page = 1)
        symbolDao.textBoxRows += textBox(11, Offset(100f, 100f), page = 1)
        val vm = viewModel()
        vm.addStrokes(listOf(line(2000, 50f, page = 1)))
        vm.lassoDone(0, aroundAll)
        assertEquals(listOf(setOf(1000L), setOf(3L), setOf(1L), setOf(9L)), vm.picked())
    }

    @Test fun aTextBoxNotShownIsNeverSelected() = runTest {
        symbolDao.textBoxRows += textBox(unseen, Offset(100f, 150f))
        val vm = viewModel()
        vm.lassoDone(0, aroundAll)
        assertEquals(setOf(9L), vm.text.lasso.ids.value)
    }

    @Test fun stillTapsOnAllCycleInkTextSymbolCoverAndSelectOneItem() = runTest {
        symbolDao.rows += symbol(4, onCover)
        symbolDao.textBoxRows += textBox(11, Offset(30f, 195f))
        val vm = viewModel()
        vm.addStrokes(listOf(line(2000, 200f)))
        val seen = List(5) {
            vm.tap(onCover)
            vm.picked()
        }
        val ink = listOf(setOf(2000L), emptySet(), emptySet(), emptySet())
        assertEquals(
            listOf(
                ink,
                listOf(emptySet(), emptySet(), emptySet(), setOf(11L)),
                listOf(emptySet(), setOf(4L), emptySet(), emptySet()),
                listOf(emptySet(), emptySet(), setOf(1L), emptySet()),
                ink,
            ),
            seen,
        )
    }

    @Test fun aTapInsideASelectionOfSeveralItemsChangesNothing() = runTest {
        val vm = viewModel()
        vm.lassoDone(0, aroundAll)
        vm.edit.loopTapped(0, onCover, 8f)
        assertEquals(listOf(setOf(1000L), setOf(3L), setOf(1L), setOf(9L)), vm.picked())
    }

    @Test fun deletingAMixedSelectionIsOneStepThatUndoSelectsAgain() = runTest {
        val vm = viewModel()
        vm.lassoDone(0, aroundAll)
        vm.deleteSelection()
        settle()
        assertTrue(vm.strokes.value.isEmpty() && vm.symbols.value.isEmpty() && vm.covers.value.isEmpty() && vm.text.boxes.value.isEmpty())
        vm.undo()
        settle()
        assertEquals(listOf(1, 1, 1, 1), listOf(vm.strokes.value.size, vm.symbols.value.size, vm.covers.value.size, vm.text.boxes.value.size))
        assertEquals(listOf(setOf(1000L), setOf(3L), setOf(1L), setOf(9L)), vm.picked())
        vm.redo()
        assertTrue(vm.strokes.value.isEmpty() && vm.symbols.value.isEmpty() && vm.covers.value.isEmpty() && vm.text.boxes.value.isEmpty())
        assertTrue(vm.picked().all { it.isEmpty() })
    }

    @Test fun undoingATextToolDeleteWithTheLassoSelectsTheBoxAsAMisfit() = runTest {
        for (target in listOf(Target.Ink, Target.All)) {
            symbolDao.rows.clear()
            symbolDao.coverRows.clear()
            symbolDao.textBoxRows.clear()
            val vm = viewModel()
            vm.pickTool(Tool.Text)
            vm.text.select(9)
            vm.deleteSelection()
            vm.pickTool(Tool.Lasso)
            vm.setTarget(target)
            vm.undo()
            settle()
            assertEquals(setOf(9L), vm.text.lasso.ids.value, "$target")
            assertEquals(Misfit(setOf(Selected.Text)), vm.misfit.current, "$target")
        }
    }

    @Test fun anUndoPuttingKindsBackOnTwoPagesSelectsNothing() = runTest {
        val vm = viewModel()
        vm.addStrokes(listOf(line(2000, 50f, page = 1)))
        vm.select(1, listOf(2000L))
        vm.text.lasso.select(setOf(9L))
        vm.deleteSelection()
        vm.undo()
        settle()
        assertEquals(2, vm.strokes.value.size)
        assertEquals(1, vm.text.boxes.value.size)
        assertTrue(vm.picked().all { it.isEmpty() })
    }

    @Test fun undoingAnEraseOverTwoPagesWithOneOffScreenSelectsNothing() = runTest {
        symbolDao.rows += symbol(4, onSymbol, page = 1)
        val vm = viewModel()
        vm.pickTool(Tool.Eraser)
        vm.setTarget(Target.All)
        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(0, Offset(50f, 50f))
        vm.eraseAt(1, onSymbol)
        vm.endErase(cancelled = false)
        settle()
        assertTrue(vm.strokes.value.isEmpty())
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
        vm.pickTool(Tool.Lasso)
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.undo()
        settle()
        assertEquals(listOf(1000L), vm.strokes.value.map { it.id })
        assertEquals(listOf(3L, 4L), vm.symbols.value.map { it.id })
        assertTrue(vm.picked().all { it.isEmpty() })
        vm.redo()
        vm.undo()
        settle()
        assertTrue(vm.picked().all { it.isEmpty() })
    }

    @Test fun anUndoPuttingBackOnePageOnScreenStillSelectsIt() = runTest {
        val vm = viewModel()
        vm.lassoDone(0, aroundAll)
        vm.deleteSelection()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.undo()
        settle()
        assertEquals(listOf(setOf(1000L), setOf(3L), setOf(1L), setOf(9L)), vm.picked())
    }

    private fun AnnotationViewModel.misfitTap(at: Offset) {
        misfit.penDown(0, at, pageSize)
        if (misfit.penUp(at, moved = false, cancelled = false)) misfit.tapAt(0, at, 4f, 8f)
    }

    @Test fun onInkOrSymbolsATapInsideASingleTextBoxsFramePicksTheTargetsItem() = runTest {
        for (target in listOf(Target.Ink, Target.Symbols)) {
            symbolDao.rows.clear()
            symbolDao.coverRows.clear()
            symbolDao.textBoxRows.clear()
            symbolDao.rows += symbol(4, Offset(104f, 104f))
            val vm = viewModel()
            vm.addStrokes(listOf(line(2000, 110f)))
            vm.pickTool(Tool.Text)
            vm.text.select(9)
            vm.deleteSelection()
            vm.pickTool(Tool.Lasso)
            vm.setTarget(target)
            vm.undo()
            settle()
            assertEquals(Misfit.Text, vm.misfit.current, "$target")
            vm.misfitTap(Offset(139f, 119f))
            assertEquals(setOf(9L), vm.text.lasso.ids.value, "$target: nothing there")
            vm.misfitTap(if (target == Target.Ink) Offset(100f, 110f) else Offset(104f, 104f))
            assertTrue(vm.text.lasso.ids.value.isEmpty(), "$target")
            assertNull(vm.misfit.current, "$target")
            if (target == Target.Ink) assertEquals(listOf(2000L), vm.selection.value?.ids) else assertEquals(setOf(4L), vm.editSelection.value?.ids)
        }
    }

    @Test fun aPenDownOutsideOrItsPageLeavingTheScreenEndsATextLassoSelection() = runTest {
        val vm = viewModel()
        vm.lassoDone(0, aroundAll)
        vm.penDownOutside()
        assertTrue(vm.picked().all { it.isEmpty() })
        vm.lassoDone(0, aroundAll)
        vm.onVisiblePages(mapOf(1 to pageSize))
        assertTrue(vm.picked().all { it.isEmpty() })
    }

    @Test fun withTheTextToolSelectingABoxOrInkClearsTheOther() = runTest {
        val vm = viewModel()
        vm.pickTool(Tool.Text)
        vm.select(0, listOf(1000L))
        vm.text.select(9)
        settle()
        assertNull(vm.selection.value)
        assertEquals(9L, vm.text.selection.value)
        vm.select(0, listOf(1000L))
        settle()
        assertNull(vm.text.selection.value)
    }

    private val other = Offset(100f, 250f)

    private fun AnnotationViewModel.press(at: Offset, hit: FrameHit, to: Offset = at): Boolean {
        val loop = edit.penDown(0, at, pageSize, 8f, hit, 10f, 6f)
        if (!loop) {
            if (to != at) edit.dragTo(to)
            edit.penUp(to, moved = to != at, cancelled = false)
        }
        return loop
    }

    @Test fun onAllAPenDownOutsideTheFrameOnAnUnselectedSymbolStartsALoopAndAStillTapSelectsIt() = runTest {
        symbolDao.rows += symbol(4, other)
        val vm = viewModel()
        vm.edit.loopTapped(0, onSymbol, 8f)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        val before = vm.symbols.value
        assertTrue(vm.press(other, FrameHit.Outside))
        settle()
        assertEquals(before, vm.symbols.value)
        vm.edit.loopTapped(0, other, 8f)
        assertEquals(setOf(4L), vm.editSelection.value?.ids)
    }

    @Test fun onSymbolsAPenDownOnAnUnselectedSymbolStillSelectsAndMovesIt() = runTest {
        symbolDao.rows += symbol(4, other)
        val vm = viewModel(Target.Symbols)
        vm.edit.loopTapped(0, onSymbol, 8f)
        assertFalse(vm.press(other, FrameHit.Outside, other + Offset(20f, 0f)))
        settle()
        assertEquals(setOf(4L), vm.editSelection.value?.ids)
        assertEquals(other.x + 20f, vm.symbols.value.single { it.id == 4L }.x)
    }

    @Test fun onAllADragInsideTheFrameMovesTheSelectionEvenWithAnotherItemOverIt() = runTest {
        symbolDao.rows += symbol(4, onSymbol)
        val vm = viewModel()
        vm.edit.loopTapped(0, onSymbol, 8f)
        vm.edit.loopTapped(0, onSymbol, 8f)
        assertEquals(setOf(3L), vm.editSelection.value?.ids)
        assertFalse(vm.press(onSymbol, FrameHit.Inside, onSymbol + Offset(20f, 0f)))
        settle()
        assertEquals(onSymbol.x + 20f, vm.symbols.value.single { it.id == 3L }.x)
        assertEquals(onSymbol.x, vm.symbols.value.single { it.id == 4L }.x)
    }

    @Test fun onAllAStillTapInsideTheFrameCyclesEveryKind() = runTest {
        symbolDao.rows += symbol(4, onCover)
        val vm = viewModel()
        vm.addStrokes(listOf(line(2000, 200f)))
        vm.edit.loopTapped(0, onCover, 8f)
        vm.edit.loopTapped(0, onCover, 8f)
        assertEquals(setOf(4L), vm.editSelection.value?.ids)
        vm.press(onCover, FrameHit.Inside)
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        vm.press(onCover, FrameHit.Inside)
        assertEquals(listOf(setOf(2000L), emptySet(), emptySet(), emptySet()), vm.picked())
    }

    @Test fun aMisfitWithTextOrSeveralKindsGetsTheGapAndInkAloneNone() = runTest {
        val placements = listOf(PagePlacement(0, pageSize, 1f, Offset.Zero))
        val density = Density(1f)
        fun AnnotationViewModel.assertGap(gap: Dp) {
            val misfit = misfit.current!!
            assertEquals(gap, misfit.frameGap, "$misfit")
            assertEquals(gap, this.misfit.groupFrame(misfit, placements)?.gap, "$misfit")
            val shown = this.misfit.unionFrame()!!.second.shownAt(placements.single(), FRAME_MIN_SIDE.value, gap.value)
            val corner = shown.center + Offset(shown.halfSize.width, shown.halfSize.height)
            assertNotNull(this.misfit.pageHit(corner + Offset(7f, 7f), placements, density), "$misfit")
            assertNull(this.misfit.pageHit(corner + Offset(9f, 9f), placements, density), "$misfit")
        }
        fun fresh(target: Target): AnnotationViewModel {
            symbolDao.rows.clear()
            symbolDao.coverRows.clear()
            symbolDao.textBoxRows.clear()
            return viewModel(target)
        }
        val text = fresh(Target.Ink)
        text.text.lasso.select(setOf(9L))
        text.assertGap(EDIT_FRAME_GAP)
        val inkText = fresh(Target.All)
        inkText.select(0, listOf(1000L))
        inkText.text.lasso.select(setOf(9L))
        inkText.assertGap(EDIT_FRAME_GAP)
        val ink = fresh(Target.Symbols)
        ink.select(0, listOf(1000L))
        ink.assertGap(0.dp)
    }
}
