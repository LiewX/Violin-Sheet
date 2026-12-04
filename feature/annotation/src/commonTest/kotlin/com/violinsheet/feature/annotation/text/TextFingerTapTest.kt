package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.ink.PagePlacement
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
import kotlin.test.assertNotNull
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

    private val page0 = PagePlacement(0, Size(200f, 300f), scale = 1f, offset = Offset.Zero)
    private val page5 = PagePlacement(5, Size(200f, 300f), scale = 1f, offset = Offset.Zero)
    private val boxBRect = Rect(100f, 100f, 160f, 120f)

    private fun TextModeState.withFingerPress(sheet: TextSheet, boxB: Long? = null) {
        fingerPress = { at ->
            when {
                shown.contains(at) -> TextPress(page0, at, sheet.boxA.id, TextGrip.Move, shown)
                boxB != null && boxBRect.contains(at) -> TextPress(page0, at, boxB, TextGrip.Move, boxBRect)
                else -> TextPress(page0, at, null, TextGrip.Move, null)
            }
        }
    }

    @Test fun withTheTextToolAFingerTapOnEmptyPagePlacesABox() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.withFingerPress(sheet)
        assertFalse(vm.onFingerTap(atEdge = false, position = Offset(40f, 100f)))
        val draft = assertNotNull(vm.text.typing.value).draft
        assertEquals(0, draft.pageIndex)
        assertEquals(40f, draft.x)
        assertNull(vm.text.typing.value?.before)
        assertEquals(draft.id, vm.text.selection.value)
    }

    @Test fun aFingerTapOnEmptyPageWithABoxSelectedOnlyFinishesThenTheNextPlaces() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.withFingerPress(sheet)
        vm.text.select(sheet.boxA.id)
        vm.onFingerTap(atEdge = false, position = Offset(40f, 100f))
        assertNull(vm.text.selection.value)
        assertNull(vm.text.typing.value)
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
        vm.onFingerTap(atEdge = false, position = Offset(40f, 100f))
        assertNotNull(vm.text.typing.value)
    }

    @Test fun aFingerTapSelectsABoxAndASecondOpensItWithTheCursorAtTheEnd() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.withFingerPress(sheet)
        vm.onFingerTap(atEdge = false, position = Offset(150f, 220f))
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        assertNull(vm.text.typing.value)
        vm.onFingerTap(atEdge = false, position = Offset(150f, 220f))
        val typing = assertNotNull(vm.text.typing.value)
        assertEquals(sheet.boxA, typing.before)
        assertEquals(sheet.boxA, typing.draft)
    }

    @Test fun aPenTapOnTheBoxAFingerSelectedOpensIt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.withFingerPress(sheet)
        vm.onFingerTap(atEdge = false, position = Offset(150f, 220f))
        vm.text.penTap(0, Offset(25f, 35f), hit = sheet.boxA.id)
        assertEquals(sheet.boxA.id, assertNotNull(vm.text.typing.value).draft.id)
    }

    @Test fun aFingerTapOnAnotherBoxWhileTypingSavesTheWordsAndSelectsIt() = runTest {
        val sheet = TextSheet(this)
        val boxB = sheet.boxA.copy(id = 2L, text = "arco")
        sheet.dao.textBoxRows += sheet.row(boxB)
        val vm = sheet.open()
        vm.text.withFingerPress(sheet, boxB = boxB.id)
        vm.text.startTyping(sheet.boxA)
        vm.text.typedRect = shown
        vm.text.editDraft(sheet.boxA.copy(text = "dolce!"))
        assertTrue(vm.onFingerTap(atEdge = false, position = Offset(120f, 110f)))
        assertNull(vm.text.typing.value)
        assertEquals(boxB.id, vm.text.selection.value)
        sheet.settle()
        assertEquals(listOf(sheet.boxA.copy(text = "dolce!"), boxB), sheet.saved())
    }

    @Test fun anEdgeTapWithTheTextToolTurnsAndPlacesNothing() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.withFingerPress(sheet)
        vm.text.select(sheet.boxA.id)
        assertFalse(vm.onFingerTap(atEdge = true, position = Offset(5f, 100f)))
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        assertNull(vm.text.typing.value)
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
    }

    @Test fun aSelectedBoxOffTheVisiblePagesDoesNotOpen() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.show(sheet.boxA.copy(pageIndex = 5))
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        vm.text.fingerPress = { at -> TextPress(page5, at, sheet.boxA.id, TextGrip.Move, shown) }
        assertFalse(vm.onFingerTap(atEdge = false, position = Offset(150f, 220f)))
        assertNull(vm.text.typing.value)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
    }

    @Test fun notTypingAMiddleTapClearsTheSelectionAndAnEdgeTapIsNotTaken() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        assertFalse(vm.onFingerTap(atEdge = true, position = Offset(5f, 220f)))
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        assertFalse(vm.onFingerTap(atEdge = false, position = Offset(150f, 220f)))
        assertNull(vm.text.selection.value)
        assertNull(vm.text.typing.value)
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
    }
}
