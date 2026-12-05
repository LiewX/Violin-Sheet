package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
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

@OptIn(ExperimentalCoroutinesApi::class)
class TextLinksTest {
    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private val url = "https://imslp.org"

    @Test fun saveStoresTheLinkAndUndoRemovesIt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.links.save(url)
        sheet.settle()
        assertEquals(url, sheet.saved().single().link)
        vm.undo()
        sheet.settle()
        assertNull(sheet.saved().single().link)
        vm.redo()
        sheet.settle()
        assertEquals(url, sheet.saved().single().link)
        assertEquals(sheet.boxA.id, vm.text.selection.value)
    }

    @Test fun editReplacesInOneStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.links.save(url)
        vm.text.links.save("https://other.org")
        sheet.settle()
        assertEquals("https://other.org", sheet.saved().single().link)
        vm.undo()
        sheet.settle()
        assertEquals(url, sheet.saved().single().link)
    }

    @Test fun removeThenUndoRestoresTheUrl() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.links.save(url)
        vm.text.links.remove()
        sheet.settle()
        assertNull(sheet.saved().single().link)
        vm.undo()
        sheet.settle()
        assertEquals(url, sheet.saved().single().link)
    }

    @Test fun sameUrlAddsNoStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.links.save(url)
        vm.text.links.save(url)
        vm.undo()
        sheet.settle()
        assertNull(sheet.saved().single().link)
    }

    @Test fun noSelectionDoesNothing() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.links.save(url)
        sheet.settle()
        assertNull(sheet.saved().single().link)
    }

    @Test fun whileTypingDoesNothing() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.penTap(0, Offset(20f, 30f), sheet.boxA.id)
        vm.text.penTap(0, Offset(20f, 30f), sheet.boxA.id)
        assertNotNull(vm.text.typing.value)
        vm.text.links.save(url)
        vm.text.endTyping()
        sheet.settle()
        assertNull(sheet.saved().single().link)
    }

    @Test fun dismissClearsThePrompt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.promptOnLinked()
        vm.text.links.dismiss()
        assertNull(vm.text.links.prompt.value)
    }

    private suspend fun TextSheet.promptOnLinked(): com.violinsheet.feature.annotation.AnnotationViewModel {
        val vm = open()
        vm.text.select(boxA.id)
        vm.text.links.save(url)
        settle()
        vm.text.links.tapped(vm.text.boxes.value.single())
        settle()
        assertEquals(LinkPrompt(boxA.id, url, true), vm.text.links.prompt.value)
        return vm
    }

    @Test fun removingTheLinkDismissesThePrompt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.promptOnLinked()
        vm.text.links.remove()
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun savingAnotherUrlDismissesThePrompt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.promptOnLinked()
        vm.text.links.save("https://other.org")
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun deletingTheBoxDismissesThePrompt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.promptOnLinked()
        vm.deleteSelection()
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun undoingTheLinkDismissesThePrompt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.promptOnLinked()
        vm.undo()
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun anUnrelatedBoxChangeKeepsThePrompt() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.promptOnLinked()
        vm.text.select(sheet.boxA.id)
        sheet.settle()
        assertEquals(LinkPrompt(sheet.boxA.id, url, true), vm.text.links.prompt.value)
    }

    @Test fun aToolChangeDismissIsOneCall() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.promptOnLinked()
        vm.dismissLink()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun aDismissBeforeTheSettingReadFinishesKeepsThePromptDown() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.links.save(url)
        sheet.settle()
        vm.text.links.tapped(vm.text.boxes.value.single())
        vm.dismissLink()
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun aChangedLinkBeforeTheSettingReadFinishesKeepsThePromptDown() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.links.save(url)
        sheet.settle()
        vm.text.links.tapped(vm.text.boxes.value.single())
        vm.text.links.save("https://other.org")
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun tappedWithoutALinkDoesNothing() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.links.tapped(sheet.boxA)
        sheet.settle()
        assertNull(vm.text.links.prompt.value)
    }

    @Test fun askBeforeOpeningDefaultsOn() {
        assertEquals(true, TextSettings.askBeforeOpening.default)
        assertEquals(true, TextSettings.askBeforeOpening in TextSettings.all)
    }
}
