package com.violinsheet.feature.annotation.text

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
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.data.text.TextBoxRow
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.InkPoint
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.StrokeTool
import com.violinsheet.feature.annotation.storedRow
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class TextStepsTest {
    private class FakeInkDao : InkDao {
        val rows = mutableListOf<InkStrokeRow>()
        override suspend fun forSheet(sheetId: Long) = rows.filter { it.sheetId == sheetId }
        override suspend fun insert(rows: List<InkStrokeRow>) {
            val ids = rows.map { it.id }.toSet()
            this.rows.removeAll { it.id in ids }
            this.rows += rows
        }
        override suspend fun delete(ids: List<Long>) {
            rows.removeAll { it.id in ids }
        }
        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) = emptyList<Long>()
    }

    private class FakeSettings : SettingDao {
        override fun observe(key: String) = flowOf<String?>(null)
        override suspend fun upsert(value: SettingValue) = Unit
        override suspend fun delete(key: String) = Unit
    }

    private val sheetId = 7L
    private val symbolDao = FakeSymbolDao()
    private val inkDao = FakeInkDao()
    private var nextId = 500L
    private val pageSize = Size(200f, 300f)
    private val black = 0xFF000000.toInt()

    private val boxA = TextBox(1L, 0, 20f, 30f, null, "dolce", true, 9f, black)
    private val boxB = TextBox(2L, 1, 40f, 60f, 80f, "rit.", false, 11f, black, link = "https://example.org")

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun row(box: TextBox) =
        TextBoxRow(box.id, sheetId, box.pageIndex, box.x, box.y, box.width, box.text, box.italic, box.size, box.colour, box.link)

    private fun saved() = symbolDao.textBoxRows.sortedBy { it.id }.map {
        TextBox(it.id, it.pageIndex, it.x, it.y, it.width, it.text, it.italic, it.size, it.colour, it.link)
    }

    private fun TestScope.viewModel(): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(inkDao, backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(FakeSettings(), backgroundScope), EraserMemory(), noScales(backgroundScope), NO_STAFF,
                ) { nextId++ }
            }
        }
        return ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
    }

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun TestScope.opened(tool: Tool = Tool.Text, pages: Set<Int> = setOf(0, 1)): AnnotationViewModel {
        symbolDao.textBoxRows += listOf(row(boxA), row(boxB))
        val vm = viewModel()
        settle()
        vm.onVisiblePages(pages.associateWith { pageSize })
        vm.pickTool(tool)
        return vm
    }

    @Test fun theSheetsTextBoxesLoadInIdOrder() = runTest {
        val vm = opened()
        assertEquals(listOf(boxA, boxB), vm.text.boxes.value)
    }

    @Test fun deleteRemovesTheSelectedBoxAndUndoRedoSwapItBack() = runTest {
        val vm = opened()
        vm.text.select(boxA.id)
        vm.deleteSelection()
        settle()
        assertEquals(listOf(boxB), vm.text.boxes.value)
        assertEquals(listOf(boxB), saved())
        assertNull(vm.text.selection.value)
        assertEquals(true, vm.canUndo.value)

        vm.undo()
        settle()
        assertEquals(listOf(boxA, boxB), vm.text.boxes.value)
        assertEquals(listOf(boxA, boxB), saved())
        assertEquals(boxA.id, vm.text.selection.value, "the Text tool selects the box put back")

        vm.redo()
        settle()
        assertEquals(listOf(boxB), vm.text.boxes.value)
        assertEquals(listOf(boxB), saved())
        assertNull(vm.text.selection.value)
    }

    @Test fun aStepKeepsIdOrderAndCopiesTheLinkThrough() = runTest {
        val vm = opened()
        val restyled = boxB.copy(italic = true, size = 14f)
        vm.text.replace(listOf(boxB), listOf(restyled))
        settle()
        assertEquals(listOf(boxA, restyled), vm.text.boxes.value)
        assertEquals(listOf(boxA, restyled), saved())
        assertEquals("https://example.org", saved().last().link)
        vm.undo()
        settle()
        assertEquals(listOf(boxA, boxB), saved())
    }

    @Test fun noChangeIsNoStep() = runTest {
        val vm = opened()
        vm.text.replace(listOf(boxA), listOf(boxA))
        assertEquals(false, vm.canUndo.value)
    }

    @Test fun theSymbolToolSelectsNoTextBoxOnUndo() = runTest {
        val vm = opened()
        vm.text.select(boxA.id)
        vm.deleteSelection()
        vm.pickTool(Tool.Symbol)
        vm.undo()
        assertEquals(listOf(boxA, boxB), vm.text.boxes.value)
        assertNull(vm.text.selection.value)
    }

    @Test fun theLassoLeavesTextBoxesUnselectedButReselectsInk() = runTest {
        inkDao.rows += storedRow(sheetId, InkStroke(9L, 0, black, 1f, listOf(InkPoint(10f, 10f, 0.5f, 0), InkPoint(30f, 10f, 0.5f, 1)), StrokeTool.Pen))
        val vm = opened()
        vm.text.select(boxA.id)
        vm.deleteSelection()
        vm.pickTool(Tool.Lasso)
        vm.undo()
        assertEquals(listOf(boxA, boxB), vm.text.boxes.value)
        assertNull(vm.text.selection.value, "Text boxes put back stay unselected with the Lasso")

        vm.select(0, listOf(9L))
        vm.deleteSelection()
        vm.undo()
        assertEquals(listOf(9L), vm.selection.value?.ids, "the Lasso still reselects Ink")
    }

    @Test fun aBoxWhosePageIsOffScreenIsNotReselected() = runTest {
        val vm = opened()
        vm.text.select(boxB.id)
        vm.deleteSelection()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.undo()
        assertEquals(listOf(boxA, boxB), vm.text.boxes.value)
        assertNull(vm.text.selection.value)
    }

    @Test fun aSelectionEndsWhenItsPageLeavesTheScreen() = runTest {
        val vm = opened()
        vm.text.select(boxB.id)
        vm.onVisiblePages(mapOf(0 to pageSize))
        assertNull(vm.text.selection.value)
    }

    @Test fun clearSelectionAndAFingerTapEndTheTextSelection() = runTest {
        val vm = opened()
        vm.text.select(boxA.id)
        vm.clearSelection()
        assertNull(vm.text.selection.value)
        vm.text.select(boxA.id)
        vm.onFingerTap()
        assertNull(vm.text.selection.value)
    }

    @Test fun selectingATextBoxClearsACoverSelectionAndTheReverse() = runTest {
        val vm = opened(tool = Tool.Cover)
        vm.text.select(boxA.id)
        vm.edit.penDown(0, Offset(40f, 40f), pageSize, 2f, FrameHit.Outside)
        vm.edit.dragTo(Offset(60f, 70f))
        vm.edit.penUp(Offset(60f, 70f), moved = true, cancelled = false)
        runCurrent()
        assertNotNull(vm.editSelection.value)
        assertNull(vm.text.selection.value)

        vm.text.select(boxA.id)
        assertNull(vm.editSelection.value)
        assertEquals(boxA.id, vm.text.selection.value)
    }

    @Test fun selectingATextBoxClearsAnInkSelectionAndTheReverse() = runTest {
        inkDao.rows += storedRow(sheetId, InkStroke(9L, 0, black, 1f, listOf(InkPoint(10f, 10f, 0.5f, 0), InkPoint(30f, 10f, 0.5f, 1)), StrokeTool.Pen))
        val vm = opened(tool = Tool.Lasso)
        vm.select(0, listOf(9L))
        vm.text.select(boxA.id)
        assertNull(vm.selection.value)
        assertEquals(boxA.id, vm.text.selection.value)

        vm.select(0, listOf(9L))
        runCurrent()
        assertNotNull(vm.selection.value)
        assertNull(vm.text.selection.value)
    }

    @Test fun aLoadThatLandsLateKeepsTheChangesMadeBeforeIt() = runTest {
        symbolDao.textBoxRows += row(boxA)
        symbolDao.returnAfterMillis = 500
        val vm = viewModel()
        val placed = TextBox(100L, 0, 60f, 90f, null, "pp", true, 9f, black)
        vm.text.replace(emptyList(), listOf(placed))
        runCurrent()
        advanceTimeBy(100)
        val edited = placed.copy(text = "pp sub.")
        vm.text.replace(listOf(placed), listOf(edited))
        settle()
        assertEquals(listOf(boxA, edited), vm.text.boxes.value)
        assertEquals(listOf(boxA, edited), saved())
        vm.undo()
        vm.undo()
        settle()
        assertEquals(listOf(boxA), vm.text.boxes.value)
        assertEquals(listOf(boxA), saved())
    }
}
