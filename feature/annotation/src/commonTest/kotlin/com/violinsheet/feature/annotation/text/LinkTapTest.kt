package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.feature.annotation.Tool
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
class LinkTapTest {
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private val url = "https://imslp.org"
    private val onLink = Offset(150f, 220f)
    private val shownA = Rect(100f, 200f, 300f, 240f)

    private fun TextSheet.openWithLink(): Pair<com.violinsheet.feature.annotation.AnnotationViewModel, Long> {
        val linkedBox = boxA.copy(id = 2L, text = "imslp", link = url)
        dao.textBoxRows += row(linkedBox)
        val vm = open()
        vm.text.links.press = { at -> linkedBox.takeIf { shownA.inflate(8f).contains(at) } }
        return vm to linkedBox.id
    }

    @Test fun aFingerTapOnALinkOpensItWhateverTheTool() = runTest {
        for (tool in listOf(Tool.Pen, Tool.Text, Tool.Symbol)) {
            val sheet = TextSheet(this)
            val (vm, _) = sheet.openWithLink()
            vm.pickTool(tool)
            assertTrue(vm.onFingerTap(atEdge = false, position = onLink), "$tool")
            sheet.settle()
            assertEquals(LinkPrompt(2L, url, true), vm.text.links.prompt.value, "$tool")
            assertNull(vm.text.typing.value)
        }
    }

    @Test fun aLinkTapAtTheEdgeIsTakenSoNoPageTurns() = runTest {
        val sheet = TextSheet(this)
        val (vm, _) = sheet.openWithLink()
        assertTrue(vm.onFingerTap(atEdge = true, position = onLink))
        sheet.settle()
        assertEquals(LinkPrompt(2L, url, true), vm.text.links.prompt.value)
    }

    @Test fun anEdgeTapOffAnyLinkStillTurns() = runTest {
        val sheet = TextSheet(this)
        val (vm, _) = sheet.openWithLink()
        assertFalse(vm.onFingerTap(atEdge = true, position = Offset(5f, 5f)))
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun aLinkTapKeepsTheSelectionWhenNotTyping() = runTest {
        val sheet = TextSheet(this)
        val (vm, _) = sheet.openWithLink()
        vm.text.select(sheet.boxA.id)
        assertTrue(vm.onFingerTap(atEdge = false, position = onLink))
        assertEquals(sheet.boxA.id, vm.text.selection.value)
    }

    @Test fun whileTypingALinkTapEndsTypingClearsTheSelectionAndOpens() = runTest {
        val sheet = TextSheet(this)
        val (vm, linkId) = sheet.openWithLink()
        vm.text.startTyping(sheet.boxA)
        vm.text.typedRect = Rect(0f, 0f, 50f, 50f)
        assertTrue(vm.onFingerTap(atEdge = false, position = onLink))
        sheet.settle()
        assertNull(vm.text.typing.value)
        assertNull(vm.text.selection.value)
        assertEquals(LinkPrompt(linkId, url, true), vm.text.links.prompt.value)
    }

    @Test fun insideTheTypedLinkedBoxOnlyTheCursorMoves() = runTest {
        val sheet = TextSheet(this)
        val (vm, _) = sheet.openWithLink()
        vm.text.startTyping(sheet.boxA.copy(link = url))
        vm.text.typedRect = shownA
        assertTrue(vm.onFingerTap(atEdge = false, position = onLink))
        sheet.settle()
        assertEquals(onLink, vm.text.cursorRequest.value)
        assertNull(vm.text.links.prompt.value)
        assertTrue(vm.text.typing.value != null)
    }

    @Test fun theSettingOffOpensDirectly() = runTest {
        val sheet = TextSheet(this, mapOf(TextSettings.askBeforeOpening.key to "false"))
        val (vm, _) = sheet.openWithLink()
        vm.onFingerTap(atEdge = false, position = onLink)
        sheet.settle()
        assertEquals(LinkPrompt(2L, url, false), vm.text.links.prompt.value)
    }

    @Test fun linkAtOnTheViewModelNeedsAPress() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        assertNull(vm.linkAt(onLink))
        val (withLink, linkId) = TextSheet(this).openWithLink()
        assertEquals(linkId, withLink.linkAt(onLink)?.id)
    }
}
