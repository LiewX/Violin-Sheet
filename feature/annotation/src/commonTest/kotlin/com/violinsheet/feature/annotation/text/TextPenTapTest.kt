package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.feature.annotation.edit.symbol.STANDARD_STAFF_SPACE
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TextPenTapTest {
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test fun tapOnEmptyPagePlacesANewBoxAndStartsTyping() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penTap(1, Offset(40f, 100f), hit = null)
        val draft = assertNotNull(vm.text.typing.value).draft
        val size = 2.2f * STANDARD_STAFF_SPACE * vm.sheetScale.value
        assertEquals(1, draft.pageIndex)
        assertEquals(40f, draft.x)
        assertEquals(100f - 0.6f * size, draft.y, 1e-4f)
        assertEquals(size, draft.size, 1e-4f)
        assertNull(draft.width)
        assertEquals("", draft.text)
        assertTrue(draft.italic)
        assertEquals(sheet.black, draft.colour)
        assertNull(vm.text.typing.value?.before)
        assertEquals(draft.id, vm.text.selection.value)
        assertTrue(draft.id != sheet.boxA.id)
    }

    @Test fun tapOnEmptyPageWithABoxSelectedOnlyFinishes() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.penTap(0, Offset(150f, 250f), hit = null)
        assertNull(vm.text.selection.value)
        assertNull(vm.text.typing.value)
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
    }

    @Test fun tapOnEmptyPageWhileTypingEndsTypingAndPlacesNothing() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penTap(0, Offset(100f, 200f), hit = null)
        val draft = assertNotNull(vm.text.typing.value).draft
        vm.text.editDraft(draft.copy(text = "pizz"))
        vm.text.penTap(0, Offset(20f, 250f), hit = null)
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertNull(vm.text.selection.value)
        assertEquals(listOf(sheet.boxA, draft.copy(text = "pizz")), sheet.saved())
    }

    @Test fun tapOnEmptyPageWhileTypingANewEmptyBoxDropsIt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penTap(0, Offset(100f, 200f), hit = null)
        vm.text.penTap(0, Offset(20f, 250f), hit = null)
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
        assertEquals(listOf(sheet.boxA), sheet.saved())
    }

    @Test fun tapOnABoxSelectsIt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penTap(0, Offset(25f, 35f), hit = sheet.boxA.id)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        assertNull(vm.text.typing.value)
    }

    @Test fun tapOnAnotherBoxWhileTypingEndsTypingThenSelectsIt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penTap(0, Offset(100f, 200f), hit = null)
        val draft = assertNotNull(vm.text.typing.value).draft
        vm.text.editDraft(draft.copy(text = "arco"))
        vm.text.penTap(0, Offset(25f, 35f), hit = sheet.boxA.id)
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        assertEquals(listOf(sheet.boxA, draft.copy(text = "arco")), sheet.saved())
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved(), "placing and typing is one step")
    }

    @Test fun tapOnTheTypedBoxKeepsTyping() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.penTap(0, Offset(25f, 35f), hit = sheet.boxA.id)
        assertEquals(sheet.boxA.id, assertNotNull(vm.text.typing.value).draft.id)
    }

    @Test fun dragFromEmptyPageEndsTypingAndClearsTheSelection() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.penDragFromPage()
        assertNull(vm.text.typing.value)
        assertNull(vm.text.selection.value)
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
    }

    @Test fun theCursorLineIsKeptOnlyWhileTyping() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val line = Rect(20f, 30f, 60f, 41f)
        vm.text.showCursorLine(line)
        assertNull(vm.text.cursorLine.value)
        vm.text.startTyping(sheet.boxA)
        vm.text.showCursorLine(line)
        assertEquals(line, vm.text.cursorLine.value)
        vm.text.endTyping()
        assertNull(vm.text.cursorLine.value)
    }
}
