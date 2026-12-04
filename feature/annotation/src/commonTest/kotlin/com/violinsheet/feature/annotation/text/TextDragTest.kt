package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.text.TextBox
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
import kotlin.test.assertSame
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TextDragTest {
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private val page = Size(600f, 800f)
    private val box = TextBox(3L, 0, 100f, 100f, null, "cresc.", true, 10f, 0)
    private val shown = Rect(100f, 100f, 180f, 120f)

    private fun drag(grip: TextGrip, from: TextBox = box, rect: Rect = shown, start: Offset = Offset(140f, 110f)) =
        TextDrag(from, rect, page, grip, start)

    @Test fun aMoveSavesTheNewPlace() {
        val moved = drag(TextGrip.Move).at(Offset(190f, 140f))
        assertEquals(150f, moved.x)
        assertEquals(130f, moved.y)
        assertNull(moved.width)
    }

    @Test fun aMoveStopsAtTheRightPageEdge() {
        assertEquals(520f, drag(TextGrip.Move).at(Offset(740f, 110f)).x)
    }

    @Test fun aMoveStopsAtTheTopPageEdge() {
        assertEquals(0f, drag(TextGrip.Move).at(Offset(140f, -90f)).y)
    }

    @Test fun aMoveStopsAtTheLeftAndBottomPageEdges() {
        val moved = drag(TextGrip.Move).at(Offset(-500f, 2000f))
        assertEquals(0f, moved.x)
        assertEquals(780f, moved.y)
    }

    @Test fun aMoveStartsFromTheShownPlace() {
        val pushed = box.copy(x = 560f, y = 790f)
        val moved = drag(TextGrip.Move, pushed, Rect(520f, 780f, 600f, 800f), Offset(560f, 790f)).at(Offset(550f, 780f))
        assertEquals(510f, moved.x)
        assertEquals(770f, moved.y)
    }

    @Test fun aMoveBackToTheStartIsTheBoxUnchanged() {
        val pushed = box.copy(x = 560f)
        val moved = drag(TextGrip.Move, pushed, Rect(520f, 100f, 600f, 120f), Offset(560f, 110f)).at(Offset(560f, 110f))
        assertSame(pushed, moved)
    }

    @Test fun aMoveIntoAnEdgeItSitsOnIsTheBoxUnchanged() {
        val pushed = box.copy(x = 560f)
        assertSame(pushed, drag(TextGrip.Move, pushed, Rect(520f, 100f, 600f, 120f), Offset(560f, 110f)).at(Offset(600f, 110f)))
    }

    @Test fun theRightHandleSetsTheWidthWithTheLeftSideFixed() {
        val widened = drag(TextGrip.Right, start = Offset(180f, 110f)).at(Offset(300f, 110f))
        assertEquals(200f, widened.width)
        assertEquals(100f, widened.x)
        assertEquals(100f, widened.y)
    }

    @Test fun theWidthIsAtLeastTwiceTheFontSize() {
        assertEquals(20f, drag(TextGrip.Right, start = Offset(180f, 110f)).at(Offset(105f, 110f)).width)
    }

    @Test fun theWidthStopsAtThePageEdge() {
        assertEquals(500f, drag(TextGrip.Right, start = Offset(180f, 110f)).at(Offset(700f, 110f)).width)
    }

    @Test fun theLeftHandleKeepsTheRightSideFixed() {
        val fixed = box.copy(width = 200f)
        val widened = drag(TextGrip.Left, fixed, Rect(100f, 100f, 300f, 120f), Offset(100f, 110f)).at(Offset(50f, 110f))
        assertEquals(50f, widened.x)
        assertEquals(250f, widened.width)
    }

    @Test fun theLeftHandleStopsAtThePageEdgeAndTheMinimum() {
        val fixed = box.copy(width = 200f)
        val left = drag(TextGrip.Left, fixed, Rect(100f, 100f, 300f, 120f), Offset(100f, 110f))
        assertEquals(0f, left.at(Offset(-50f, 110f)).x)
        assertEquals(300f, left.at(Offset(-50f, 110f)).width)
        assertEquals(280f, left.at(Offset(400f, 110f)).x)
        assertEquals(20f, left.at(Offset(400f, 110f)).width)
    }

    @Test fun aHandleDragMakesAnAutomaticWidthFixed() {
        assertEquals(90f, drag(TextGrip.Right, start = Offset(180f, 110f)).at(Offset(190f, 110f)).width)
    }

    @Test fun aHandleDragBackToTheStartKeepsTheAutomaticWidth() {
        assertSame(box, drag(TextGrip.Right, start = Offset(180f, 110f)).at(Offset(180f, 130f)))
    }

    @Test fun aHandleDragSavesTheShownLeftOfAPushedBox() {
        val pushed = box.copy(x = 560f, y = 790f)
        val widened = drag(TextGrip.Right, pushed, Rect(520f, 780f, 600f, 800f), Offset(600f, 790f)).at(Offset(590f, 790f))
        assertEquals(520f, widened.x)
        assertEquals(70f, widened.width)
        assertEquals(790f, widened.y)
    }

    @Test fun aDragIsOneStepAtTheLift() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val a = sheet.boxA
        assertTrue(vm.text.startDrag(a.id, TextGrip.Move, Rect(20f, 30f, 60f, 40f), sheet.pageSize, Offset(30f, 35f)))
        assertTrue(vm.text.busy)
        assertEquals(a.id, vm.text.selection.value)
        vm.text.dragTo(Offset(40f, 45f))
        vm.text.dragTo(Offset(50f, 55f))
        assertEquals(a.copy(x = 40f, y = 50f), vm.text.boxes.value.single())
        assertFalse(vm.canUndo.value)
        vm.text.endDrag()
        sheet.settle()
        assertFalse(vm.text.busy)
        assertEquals(listOf(a.copy(x = 40f, y = 50f)), sheet.saved())
        vm.undo()
        sheet.settle()
        assertEquals(listOf(a), sheet.saved())
        assertEquals(listOf(a), vm.text.boxes.value)
        assertFalse(vm.canUndo.value, "one step")
    }

    @Test fun aDragBackToTheStartIsNoStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val a = sheet.boxA
        vm.text.startDrag(a.id, TextGrip.Move, Rect(20f, 30f, 60f, 40f), sheet.pageSize, Offset(30f, 35f))
        vm.text.dragTo(Offset(40f, 45f))
        vm.text.dragTo(Offset(30f, 35f))
        vm.text.endDrag()
        sheet.settle()
        assertFalse(vm.canUndo.value)
        assertEquals(listOf(a), vm.text.boxes.value)
        assertEquals(listOf(a), sheet.saved())
    }

    @Test fun aCancelledDragPutsTheBoxBackWithNoStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val a = sheet.boxA
        vm.text.startDrag(a.id, TextGrip.Right, Rect(20f, 30f, 60f, 40f), sheet.pageSize, Offset(60f, 35f))
        vm.text.dragTo(Offset(100f, 35f))
        vm.text.cancelDrag()
        sheet.settle()
        assertFalse(vm.text.busy)
        assertFalse(vm.canUndo.value)
        assertEquals(listOf(a), vm.text.boxes.value)
        assertEquals(listOf(a), sheet.saved())
    }

    @Test fun aDragEndsTypingInAnotherBoxFirst() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penTap(1, Offset(40f, 100f), hit = null)
        val draft = vm.text.typing.value!!.draft
        vm.text.editDraft(draft.copy(text = "pizz."))
        vm.text.startDrag(sheet.boxA.id, TextGrip.Move, Rect(20f, 30f, 60f, 40f), sheet.pageSize, Offset(30f, 35f))
        assertNull(vm.text.typing.value)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        vm.text.endDrag()
        sheet.settle()
        assertEquals(listOf(sheet.boxA, draft.copy(text = "pizz.")), sheet.saved())
    }

    @Test fun aDragOfAMissingBoxDoesNothing() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        assertFalse(vm.text.startDrag(99L, TextGrip.Move, Rect(20f, 30f, 60f, 40f), sheet.pageSize, Offset(30f, 35f)))
        assertFalse(vm.text.busy)
        vm.text.dragTo(Offset(40f, 45f))
        vm.text.endDrag()
        assertFalse(vm.canUndo.value)
        assertEquals(listOf(sheet.boxA), vm.text.boxes.value)
    }

    @Test fun aDoubleTapStartsTypingInTheBox() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penDoubleTap(sheet.boxA.id)
        assertEquals(sheet.boxA, vm.text.typing.value?.draft)
        assertEquals(sheet.boxA, vm.text.typing.value?.before)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
        vm.text.endTyping()
        assertFalse(vm.canUndo.value)
    }
}
