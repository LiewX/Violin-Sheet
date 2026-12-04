package com.violinsheet.feature.annotation.text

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
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.Tool
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.noScales
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
internal class TextSheet(private val scope: TestScope, private val stored: Map<String, String> = emptyMap()) {
    private class FakeInkDao : InkDao {
        override suspend fun forSheet(sheetId: Long) = emptyList<InkStrokeRow>()
        override suspend fun insert(rows: List<InkStrokeRow>) = Unit
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) = emptyList<Long>()
    }

    private class FakeSettings(private val stored: Map<String, String>) : SettingDao {
        override fun observe(key: String) = flowOf(stored[key])
        override suspend fun upsert(value: SettingValue) = Unit
        override suspend fun delete(key: String) = Unit
    }

    val sheetId = 7L
    val dao = FakeSymbolDao()
    val repository = SymbolRepository(dao, scope.backgroundScope)
    val pageSize = Size(200f, 300f)
    val black = 0xFF000000.toInt()
    val boxA = TextBox(1L, 0, 20f, 30f, null, "dolce", true, 9f, black)
    val store = ViewModelStore()

    fun row(box: TextBox) =
        TextBoxRow(box.id, sheetId, box.pageIndex, box.x, box.y, box.width, box.text, box.italic, box.size, box.colour, box.link)

    fun saved() = dao.textBoxRows.sortedBy { it.id }.map {
        TextBox(it.id, it.pageIndex, it.x, it.y, it.width, it.text, it.italic, it.size, it.colour, it.link)
    }

    fun settle() {
        scope.advanceTimeBy(1_000)
        scope.runCurrent()
    }

    fun open(): AnnotationViewModel {
        dao.textBoxRows += row(boxA)
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(FakeInkDao(), scope.backgroundScope), repository,
                    SettingsStore(FakeSettings(stored),scope.backgroundScope), EraserMemory(), noScales(scope.backgroundScope), NO_STAFF,
                )
            }
        }
        val vm = ViewModelProvider.create(store, factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.pickTool(Tool.Text)
        return vm
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TextTypingTest {
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun newBox(sheet: TextSheet) = TextBox(50L, 1, 10f, 10f, null, "", true, 9f, sheet.black)

    @Test fun placingAndTypingIsOneStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val box = newBox(sheet)
        vm.text.startTyping(box)
        vm.text.editDraft(box.copy(text = "c"))
        vm.text.editDraft(box.copy(text = "cresc."))
        vm.text.endTyping()
        sheet.settle()
        val typed = box.copy(text = "cresc.")
        assertEquals(listOf(sheet.boxA, typed), vm.text.boxes.value)
        assertEquals(listOf(sheet.boxA, typed), sheet.saved())
        assertNull(vm.text.typing.value)
        assertEquals(typed.id, vm.text.selection.value, "the box stays selected")

        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value, "one step")

        vm.redo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA, typed), sheet.saved())
    }

    @Test fun editingWordsIsOneStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolc"))
        vm.text.editDraft(sheet.boxA.copy(text = "dolcissimo"))
        vm.text.endTyping()
        sheet.settle()
        assertEquals(listOf(sheet.boxA.copy(text = "dolcissimo")), sheet.saved())
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value)
    }

    @Test fun noChangeIsNoStepEvenAfterAnAutosave() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolcex"))
        sheet.settle()
        assertEquals("dolcex", sheet.saved().single().text)
        vm.text.editDraft(sheet.boxA)
        vm.text.endTyping()
        sheet.settle()
        assertFalse(vm.canUndo.value)
        assertEquals(listOf(sheet.boxA), sheet.saved())
    }

    @Test fun aStyleChangeWhileTypingIsInsideTheSameStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce e"))
        vm.text.editDraft(sheet.boxA.copy(text = "dolce e", italic = false, colour = 0xFFFF0000.toInt(), size = 12f, width = 60f))
        vm.text.endTyping()
        sheet.settle()
        assertEquals(listOf(sheet.boxA.copy(text = "dolce e", italic = false, colour = 0xFFFF0000.toInt(), size = 12f, width = 60f)), sheet.saved())
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value)
    }

    @Test fun aStyleOnlyChangeIsAStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(italic = false))
        vm.text.endTyping()
        assertTrue(vm.canUndo.value)
    }

    @Test fun anEmptyNewBoxDisappearsWithNoStepAndNoRow() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val box = newBox(sheet)
        vm.text.startTyping(box)
        vm.text.editDraft(box.copy(text = "p"))
        sheet.settle()
        vm.text.editDraft(box.copy(text = " \n "))
        vm.text.endTyping()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value)
        assertNull(vm.text.selection.value)
    }

    @Test fun anEmptiedExistingBoxIsDeletedAsOneStepAndUndoBringsItsWordsBack() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = ""))
        vm.text.endTyping()
        sheet.settle()
        assertEquals(emptyList(), vm.text.boxes.value)
        assertEquals(emptyList(), sheet.saved())
        assertNull(vm.text.selection.value)
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value)
    }

    @Test fun theDraftIsSaved500MsAfterTheLastChange() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce m"))
        advanceTimeBy(300)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce mo"))
        advanceTimeBy(450)
        runCurrent()
        assertEquals("dolce", sheet.saved().single().text, "not before 500 ms of quiet")
        advanceTimeBy(100)
        runCurrent()
        assertEquals("dolce mo", sheet.saved().single().text)
        assertFalse(vm.canUndo.value, "an autosave is no step")
    }

    @Test fun aFailedAutosaveIsShown() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        sheet.dao.failWrites = true
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce m"))
        sheet.settle()
        assertTrue(vm.saveFailed.value)
    }

    @Test fun aBlankDraftIsNeverSaved() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "  "))
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        val box = newBox(sheet)
        vm.text.startTyping(box)
        sheet.settle()
        vm.text.editDraft(box.copy(text = "\n"))
        sheet.settle()
        assertTrue(sheet.saved().none { it.id == box.id })
    }

    @Test fun readsAreHeldWhileTypingAndReleasedAfterTheLastWrite() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce assai"))
        val read = backgroundScope.async { sheet.repository.textBoxes(sheet.sheetId) }
        sheet.settle()
        assertFalse(read.isCompleted, "a reopened Sheet waits for typing to end")
        vm.text.editDraft(sheet.boxA.copy(text = "dolce assai!"))
        vm.text.endTyping()
        sheet.settle()
        assertEquals("dolce assai!", read.await().single().text)
    }

    @Test fun typingStartedBeforeTheLoadHoldsReadsOnlyOnceItLands() = runTest {
        val sheet = TextSheet(this)
        sheet.dao.readAfterMillis = 2_000
        val vm = sheet.open()
        val box = newBox(sheet)
        vm.text.startTyping(box)
        assertEquals(listOf(box), vm.text.boxes.value, "the load hasn't landed yet")
        vm.text.editDraft(box.copy(text = "pp"))
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(listOf(sheet.boxA, box.copy(text = "pp")), vm.text.boxes.value, "the load landed and kept the new box")
        val read = backgroundScope.async { sheet.repository.textBoxes(sheet.sheetId) }
        advanceTimeBy(3_000)
        runCurrent()
        assertFalse(read.isCompleted)
        vm.text.endTyping()
        advanceTimeBy(3_000)
        runCurrent()
        assertTrue(read.isCompleted)
    }

    @Test fun clearingTheViewModelEndsTyping() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce!"))
        sheet.store.clear()
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertEquals("dolce!", sheet.saved().single().text)
        val read = backgroundScope.async { sheet.repository.textBoxes(sheet.sheetId) }
        sheet.settle()
        assertTrue(read.isCompleted, "the hold is released")
    }

    @Test fun undoWhileTypingANewBoxTakesItAllBackAsOneStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val box = newBox(sheet)
        vm.text.startTyping(box)
        vm.text.editDraft(box.copy(text = "rit."))
        assertTrue(vm.text.typing.value!!.takesBack)
        vm.undo()
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value)
        vm.redo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA, box.copy(text = "rit.")), sheet.saved())
    }

    @Test fun undoOnANewBoxWithoutWordsOnlyDropsTheBox() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.deleteSelection()
        val box = newBox(sheet)
        vm.text.startTyping(box)
        assertTrue(vm.text.typing.value!!.takesBack, "Undo is enabled")
        vm.undo()
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertEquals(emptyList(), vm.text.boxes.value)
        assertTrue(vm.canUndo.value, "the delete before is still there to undo")
        assertFalse(vm.canRedo.value)
    }

    @Test fun undoWhileEditingAnExistingBoxRestoresItsWords() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce?"))
        sheet.settle()
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertEquals(sheet.boxA.id, vm.text.selection.value, "the Text tool reselects the box put back")
        vm.redo()
        sheet.settle()
        assertEquals("dolce?", sheet.saved().single().text)
    }

    @Test fun undoWithNothingChangedUndoesThePreviousStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val restyled = sheet.boxA.copy(size = 15f)
        vm.text.replace(listOf(sheet.boxA), listOf(restyled))
        vm.text.startTyping(restyled)
        assertFalse(vm.text.typing.value!!.takesBack)
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value)
    }

    @Test fun deleteWhileTypingIsTwoSteps() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce sempre"))
        vm.deleteSelection()
        sheet.settle()
        assertEquals(emptyList(), sheet.saved())
        vm.undo()
        sheet.settle()
        assertEquals("dolce sempre", sheet.saved().single().text)
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value)
    }

    @Test fun aToolChangeEndsTypingAndClearsTheSelection() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce."))
        vm.pickTool(Tool.Pen)
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertNull(vm.text.selection.value)
        assertEquals("dolce.", sheet.saved().single().text)
        assertTrue(vm.canUndo.value)
    }
}
