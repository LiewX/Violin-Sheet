package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TextFingerTapTest {
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private val shown = Rect(100f, 200f, 300f, 240f)

    @Test fun aTapInsideTheTypedBoxRequestsTheCursorThere() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.typedRect = shown
        assertTrue(vm.onFingerTap(atEdge = false, position = Offset(150f, 220f)))
        assertEquals(Offset(150f, 220f), vm.text.cursorRequest.value)
        assertTrue(vm.text.typing.value != null, "typing goes on")
        vm.text.takeCursorRequest()
        assertNull(vm.text.cursorRequest.value)
    }

    @Test fun aPenDragFromInsideTheTypedBoxRequestsASelectionUntilTypingEnds() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        assertFalse(vm.text.requestSelection(Offset(150f, 220f), Offset(250f, 220f)), "not typing")
        vm.text.startTyping(sheet.boxA)
        vm.text.typedRect = shown
        assertFalse(vm.text.requestSelection(Offset(50f, 50f), Offset(150f, 220f)), "starts outside")
        assertNull(vm.text.selectRequest.value)
        assertTrue(vm.text.requestSelection(Offset(150f, 220f), Offset(250f, 220f)))
        assertEquals(Offset(150f, 220f) to Offset(250f, 220f), vm.text.selectRequest.value)
        vm.text.takeSelectRequest()
        assertNull(vm.text.selectRequest.value)
        vm.text.requestSelection(Offset(150f, 220f), Offset(400f, 220f))
        vm.text.endTyping()
        assertNull(vm.text.selectRequest.value)
    }

    @Test fun aTapOutsideEndsTypingAndClearsTheSelection() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.typedRect = shown
        vm.text.editDraft(sheet.boxA.copy(text = "dolce!"))
        assertTrue(vm.onFingerTap(atEdge = false, position = Offset(50f, 50f)))
        assertNull(vm.text.typing.value)
        assertNull(vm.text.selection.value)
        assertNull(vm.text.cursorRequest.value)
        sheet.settle()
        assertEquals("dolce!", sheet.saved().single().text)
    }

    @Test fun anEdgeTapWhileTypingEndsTypingAndIsTaken() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.typedRect = shown
        assertTrue(vm.onFingerTap(atEdge = true, position = Offset(5f, 220f)))
        assertNull(vm.text.typing.value)
        assertNull(vm.text.selection.value)
    }

    @Test fun notTypingAMiddleTapClearsTheSelectionAndAnEdgeTapIsNotTaken() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        assertFalse(vm.onFingerTap(atEdge = true, position = Offset(5f, 220f)))
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        vm.onFingerTap(atEdge = false, position = Offset(150f, 220f))
        assertNull(vm.text.selection.value)
    }
}
