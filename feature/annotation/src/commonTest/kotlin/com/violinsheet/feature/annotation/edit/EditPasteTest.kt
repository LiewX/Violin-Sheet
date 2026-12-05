package com.violinsheet.feature.annotation.edit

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
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.data.symbol.CoverRow
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.InkPoint
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.StrokeTool
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.Misfit
import com.violinsheet.feature.annotation.Target
import com.violinsheet.feature.annotation.Tool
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
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EditPasteTest {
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

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun box(l: Float, t: Float, r: Float, b: Float) = listOf(Offset(l, t), Offset(r, t), Offset(r, b), Offset(l, b))

    private fun fingering(id: Long, x: Float, y: Float) = SymbolRow(id, sheetId, 0, "fingering.1", x, y, 1f, black, null, null, null)

    private fun line(id: Long, y: Float) =
        InkStroke(id, 0, black, 1f, List(101) { InkPoint(it.toFloat(), y, 0.5f, it.toLong()) }, StrokeTool.Pen)

    private fun TestScope.viewModel(pages: Map<Int, Size> = mapOf(0 to pageSize, 1 to pageSize)): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(FakeInkDao(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(pages)
        vm.lassoOn(Target.Symbols)
        return vm
    }

    private fun AnnotationViewModel.lassoOn(target: Target) {
        pickTool(if (target == Target.Ink) Tool.Pen else Tool.Symbol)
        pickTool(Tool.Lasso)
        if (target == Target.All) setTarget(Target.All)
    }

    private fun AnnotationViewModel.loopAround(points: List<Offset>) {
        assertTrue(edit.penDown(0, points.first(), pageSize, reach, FrameHit.Outside), "a loop starts")
        edit.loopDone(0, points)
    }

    private fun AnnotationViewModel.copied(points: List<Offset>) {
        loopAround(points)
        assertNotNull(editSelection.value)
        copySelection()
        assertTrue(canPaste.value)
    }

    private fun AnnotationViewModel.newest(): Symbol = symbols.value.maxBy { it.id }

    private fun AnnotationViewModel.newestCover(): Cover = covers.value.maxBy { it.id }

    private fun near(expected: Float, actual: Float, what: String) =
        assertTrue(abs(expected - actual) < 0.01f, "$what: expected $expected, was $actual")

    @Test fun pastesOnTheSourcePageStepBy12PagePointsAndUndonePastesDontCount() = runTest {
        symbolDao.rows += fingering(3, 100f, 60f)
        val vm = viewModel()
        vm.copied(box(80f, 40f, 120f, 80f))
        vm.onPenDown(0)
        vm.paste()
        val first = vm.newest()
        assertEquals(listOf(3L, first.id), vm.symbols.value.map { it.id })
        assertEquals(Offset(112f, 72f), Offset(first.x, first.y))
        assertEquals(1f, first.scale)
        assertEquals(0, first.pageIndex)
        assertEquals(setOf(first.id), vm.editSelection.value?.ids)
        vm.paste()
        assertEquals(Offset(124f, 84f), Offset(vm.newest().x, vm.newest().y))
        vm.undo()
        vm.paste()
        assertEquals(Offset(124f, 84f), Offset(vm.newest().x, vm.newest().y), "the undone paste doesn't count")
        assertEquals(3, vm.symbols.value.size)
    }

    @Test fun aNewCopyRestartsTheStepCount() = runTest {
        symbolDao.rows += fingering(3, 100f, 60f)
        val vm = viewModel()
        vm.copied(box(80f, 40f, 120f, 80f))
        vm.onPenDown(0)
        vm.paste()
        vm.paste()
        vm.copySelection()
        vm.paste()
        assertEquals(Offset(136f, 96f), Offset(vm.newest().x, vm.newest().y))
    }

    @Test fun onAnotherPageASymbolKeepsItsPlaceAndFactorAndTakesThatPagesScale() = runTest {
        symbolDao.rows += fingering(3, 100f, 60f)
        val vm = viewModel()
        vm.setPageSpaces(mapOf(1 to 10f))
        vm.copied(box(80f, 40f, 120f, 80f))
        assertEquals(1.17f, vm.editSelection.value!!.frame.halfSize.width, 0.001f)
        vm.onPenDown(1)
        vm.paste()
        val pasted = vm.newest()
        assertEquals(1, pasted.pageIndex)
        assertEquals(Offset(100f, 60f), Offset(pasted.x, pasted.y))
        assertEquals(1f, pasted.scale)
        val selection = assertNotNull(vm.editSelection.value)
        assertEquals(1, selection.pageIndex)
        assertEquals(2.34f, selection.frame.halfSize.width, 0.001f)
    }

    @Test fun aSymbolThatTheNewPagesScaleMakesStickOutIsPushedInside() = runTest {
        symbolDao.rows += fingering(3, 196f, 60f)
        val vm = viewModel()
        vm.setPageSpaces(mapOf(1 to 20f))
        vm.copied(box(180f, 40f, 199f, 80f))
        vm.onPenDown(1)
        vm.paste()
        near(200f - 4.68f, vm.newest().x, "x")
    }

    @Test fun aSymbolIsCopiedWhereItIsDrawnNotWhereItIsStored() = runTest {
        symbolDao.rows += fingering(3, 199.5f, 60f)
        val vm = viewModel(mapOf(0 to pageSize, 1 to Size(400f, 600f)))
        vm.copied(box(180f, 40f, 205f, 80f))
        vm.onPenDown(1)
        vm.paste()
        near(200f - 1.17f, vm.newest().x, "x")
    }

    @Test fun aSelectionWiderThanThePageIsScaledDownToFitWithItsGlyphs() = runTest {
        symbolDao.coverRows += CoverRow(1, sheetId, 0, 10f, 100f, 160f, 120f, cream)
        symbolDao.rows += fingering(3, 85f, 110f)
        val vm = viewModel(mapOf(0 to pageSize, 1 to Size(100f, 300f)))
        vm.copied(box(5f, 95f, 165f, 125f))
        vm.onPenDown(1)
        vm.paste()
        val pasted = vm.newest()
        near(100f / 150f, pasted.scale, "factor = page width 100 / box width 150")
        near(50f, pasted.x, "x")
        near(110f, pasted.y, "y")
        val cover = vm.newestCover()
        assertEquals(1, cover.pageIndex)
        near(0f, cover.left, "left")
        near(100f, cover.right, "right")
        near(103.333f, cover.top, "top")
        near(116.667f, cover.bottom, "bottom")
    }

    @Test fun aPasteWithCoversIsOneUndoStepWithItsColour() = runTest {
        symbolDao.coverRows += CoverRow(1, sheetId, 0, 40f, 40f, 100f, 100f, cream)
        symbolDao.rows += fingering(3, 70f, 80f)
        val vm = viewModel()
        vm.copied(box(30f, 30f, 110f, 110f))
        vm.onPenDown(1)
        vm.paste()
        val cover = vm.newestCover()
        assertEquals(1, cover.pageIndex)
        assertEquals(cream, cover.colour)
        assertEquals(40f, cover.left)
        assertEquals(setOf(cover.id), vm.editSelection.value?.coverIds)
        settle()
        assertEquals(2, vm.symbols.value.size)
        vm.undo()
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
        assertEquals(listOf(1L), vm.covers.value.map { it.id })
        assertNull(vm.editSelection.value)
        vm.redo()
        assertEquals(2, vm.symbols.value.size)
        assertEquals(2, vm.covers.value.size)
        assertEquals(setOf(cover.id), vm.editSelection.value?.coverIds)
    }

    @Test fun aPastedCoverErasesNoSymbolUnderIt() = runTest {
        symbolDao.coverRows += CoverRow(1, sheetId, 0, 40f, 40f, 60f, 60f, cream)
        symbolDao.rows += fingering(3, 62f, 62f)
        val vm = viewModel()
        vm.loopAround(box(35f, 35f, 61f, 61f))
        assertEquals(setOf(1L), vm.editSelection.value?.coverIds)
        assertEquals(emptySet(), vm.editSelection.value?.ids)
        vm.copySelection()
        vm.onPenDown(0)
        vm.paste()
        assertEquals(52f, vm.newestCover().left)
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
    }

    @Test fun anEditPasteWithTargetInkIsAMisfitAndFitsOnSymbolsAndAll() = runTest {
        symbolDao.rows += fingering(3, 100f, 60f)
        val vm = viewModel()
        vm.copied(box(80f, 40f, 120f, 80f))
        vm.onPenDown(0)
        for ((target, misfit) in listOf(Target.Ink to Misfit.Edit, Target.Symbols to null, Target.All to null)) {
            vm.lassoOn(target)
            vm.paste()
            assertNotNull(vm.editSelection.value, "$target")
            assertEquals(misfit, vm.misfit.current, "$target")
        }
    }

    @Test fun anInkCopyReplacesAnEditCopy() = runTest {
        symbolDao.rows += fingering(3, 100f, 60f)
        val vm = viewModel()
        vm.addStrokes(listOf(line(1000, 150f)))
        vm.copied(box(80f, 40f, 120f, 80f))
        vm.lassoOn(Target.Ink)
        vm.lassoDone(0, box(-10f, 140f, 110f, 160f))
        vm.copySelection()
        vm.onPenDown(0)
        vm.paste()
        assertEquals(2, vm.strokes.value.size)
        assertEquals(listOf(3L), vm.symbols.value.map { it.id })
    }

    @Test fun anEditPasteClearsAnInkSelection() = runTest {
        symbolDao.rows += fingering(3, 100f, 60f)
        val vm = viewModel()
        vm.addStrokes(listOf(line(1000, 150f)))
        vm.copied(box(80f, 40f, 120f, 80f))
        vm.lassoOn(Target.Ink)
        vm.lassoDone(0, box(-10f, 140f, 110f, 160f))
        assertNotNull(vm.selection.value)
        vm.onPenDown(0)
        vm.paste()
        assertNull(vm.selection.value)
        assertEquals(setOf(vm.newest().id), vm.editSelection.value?.ids)
    }

    @Test fun aMixedOrTextSelectionIsNotCopied() = runTest {
        symbolDao.rows += fingering(3, 100f, 60f)
        val vm = viewModel()
        vm.addStrokes(listOf(line(1000, 70f)))
        vm.lassoOn(Target.All)
        vm.lassoDone(0, box(-10f, 40f, 130f, 80f))
        assertNotNull(vm.selection.value)
        assertNotNull(vm.editSelection.value)
        vm.copySelection()
        assertFalse(vm.canPaste.value)
        vm.clearSelection()
        vm.text.lasso.select(setOf(9L))
        vm.copySelection()
        assertFalse(vm.canPaste.value)
    }
}
