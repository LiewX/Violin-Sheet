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
import com.violinsheet.core.ink.EraseMode
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.InkPoint
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.StrokeTool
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
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class GroupMoveTest {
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
    private val aroundAll = listOf(Offset(0f, 30f), Offset(195f, 30f), Offset(195f, 240f), Offset(0f, 240f))
    private val grab = Offset(60f, 100f)

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_500)
        runCurrent()
    }

    private fun TestScope.viewModel(samplePaper: suspend (Int, Size, Rect) -> Int = { _, _, _ -> cream }): AnnotationViewModel {
        symbolDao.coverRows += CoverRow(1, 7, 0, 20f, 180f, 60f, 220f, cream)
        symbolDao.rows += SymbolRow(3, 7, 0, "fingering.1", 60f, 150f, 1f, 0xFF000000.toInt(), null, null, null)
        symbolDao.textBoxRows += TextBoxRow(9, 7, 0, 120f, 100f, null, "dolce", false, 9f, 0xFF000000.toInt(), null)
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    7, InkRepository(FakeInkDao(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                    samplePaper = samplePaper,
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.text.lasso.shown = { box -> Rect(box.x, box.y, box.x + 40f, box.y + 20f) }
        vm.addStrokes(listOf(InkStroke(1000, 0, 0xFF000000.toInt(), 1f, List(101) { InkPoint(10f + it, 50f, 0.5f, it.toLong()) }, StrokeTool.Pen)))
        vm.pickTool(Tool.Lasso)
        vm.setTarget(Target.All)
        vm.lassoDone(0, aroundAll)
        return vm
    }

    private fun AnnotationViewModel.places() = listOf(
        strokes.value.single { it.id == 1000L }.points.first().let { Offset(it.x, it.y) },
        symbols.value.single { it.id == 3L }.let { Offset(it.x, it.y) },
        covers.value.single { it.id == 1L }.let { Offset(it.left, it.top) },
        text.boxes.value.single { it.id == 9L }.let { Offset(it.x, it.y) },
    )

    private val home = listOf(Offset(10f, 50f), Offset(60f, 150f), Offset(20f, 180f), Offset(120f, 100f))

    private fun movedBy(d: Offset) = home.map { it + d }

    private fun AnnotationViewModel.groupMove(to: Offset, cancelled: Boolean = false) {
        misfit.penDown(0, grab, pageSize)
        misfit.dragTo(to)
        misfit.penUp(to, moved = true, cancelled = cancelled)
    }

    @Test fun aMixedSelectionMovesEveryMemberByTheSameDelta() = runTest {
        val vm = viewModel()
        vm.groupMove(grab + Offset(30f, 20f))
        settle()
        assertEquals(movedBy(Offset(30f, 20f)), vm.places())
    }

    @Test fun theUnionFrameFollowsTheGroupMoveLive() = runTest {
        val vm = viewModel()
        val (page, before) = assertNotNull(vm.misfit.unionFrame())
        vm.misfit.penDown(0, grab, pageSize)
        vm.misfit.dragTo(grab + Offset(30f, 20f))
        val (_, during) = assertNotNull(vm.misfit.unionFrame())
        assertEquals(0, page)
        assertEquals(before.copy(center = before.center + Offset(30f, 20f)), during)
        vm.misfit.penUp(grab + Offset(30f, 20f), moved = true, cancelled = false)
    }

    @Test fun theGroupStopsAtThePageEdgeAsOne() = runTest {
        val vm = viewModel()
        vm.groupMove(grab + Offset(500f, 0f))
        settle()
        assertEquals(movedBy(Offset(40f, 0f)), vm.places())
    }

    @Test fun oneUndoPutsEveryMemberBackAndRedoMovesThemAllAgain() = runTest {
        val vm = viewModel()
        vm.groupMove(grab + Offset(30f, 20f))
        assertTrue(vm.history.groupOpen)
        settle()
        assertFalse(vm.history.groupOpen)
        vm.undo()
        assertEquals(home, vm.places())
        vm.redo()
        assertEquals(movedBy(Offset(30f, 20f)), vm.places())
        vm.undo()
        vm.undo()
        assertEquals(emptyList(), vm.strokes.value)
    }

    @Test fun aStepFromAnotherGestureDuringTheCoverSampleLandsOnItsOwnBeforeTheMove() = runTest {
        val vm = viewModel()
        vm.groupMove(grab + Offset(30f, 20f))
        vm.addStrokes(listOf(InkStroke(2000, 0, 0xFF000000.toInt(), 1f, List(11) { InkPoint(10f + it, 250f, 0.5f, it.toLong()) }, StrokeTool.Pen)))
        settle()
        assertFalse(vm.history.groupOpen)
        vm.undo()
        assertEquals(home, vm.places())
        assertTrue(vm.strokes.value.any { it.id == 2000L })
        vm.undo()
        assertEquals(listOf(1000L), vm.strokes.value.map { it.id })
        assertEquals(home, vm.places())
    }

    @Test fun anEraserWhileTheCoverSampleRunsErasesNothing() = runTest {
        val vm = viewModel()
        vm.groupMove(grab + Offset(30f, 20f))
        val held = listOf(vm.selection.value?.ids, vm.editSelection.value?.ids, vm.editSelection.value?.coverIds)
        assertTrue(held.all { !it.isNullOrEmpty() })
        vm.beginErase(Eraser(EraseMode.Stroke, 4f))
        vm.eraseAt(0, Offset(60f, 70f))
        vm.endErase(false)
        assertEquals(held, listOf(vm.selection.value?.ids, vm.editSelection.value?.ids, vm.editSelection.value?.coverIds))
        settle()
        assertEquals(movedBy(Offset(30f, 20f)), vm.places())
        vm.undo()
        assertEquals(home, vm.places())
    }

    @Test fun aFailedCoverSampleStillClosesTheGroup() = runTest {
        val vm = viewModel(samplePaper = { _, _, _ -> error("render refused") })
        vm.groupMove(grab + Offset(30f, 20f))
        settle()
        assertFalse(vm.history.groupOpen)
        vm.undo()
        assertEquals(home, vm.places())
    }

    @Test fun aCancelledGroupMovePutsEveryMemberBackAndRecordsNothing() = runTest {
        val vm = viewModel()
        vm.groupMove(grab + Offset(30f, 20f), cancelled = true)
        settle()
        assertFalse(vm.history.groupOpen)
        assertEquals(home, vm.places())
        vm.undo()
        assertEquals(emptyList(), vm.strokes.value)
    }
}
