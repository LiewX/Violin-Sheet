package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EditSettings
import com.violinsheet.feature.annotation.Panel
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
class TextStyleTest {
    private val blue = EditSettings.symbolPalette.default[1]
    private val red = EditSettings.symbolPalette.default[2]
    private val brown = 0xFF6D4C41.toInt()

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun placeBox(sheet: TextSheet, vm: AnnotationViewModel, words: String = "pizz."): TextBox {
        vm.text.penTap(1, Offset(50f, 100f), null)
        val draft = vm.text.typing.value!!.draft
        vm.text.editDraft(draft.copy(text = words))
        vm.text.endTyping()
        sheet.settle()
        return vm.text.boxes.value.single { it.id == draft.id }
    }

    @Test fun aFontChangeOnASelectedBoxIsOneStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.style.setItalic(false)
        sheet.settle()
        assertEquals(listOf(sheet.boxA.copy(italic = false)), sheet.saved())
        assertTrue(vm.text.style.next.value.italic, "the next box keeps its font")
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value, "one step")
    }

    @Test fun aColourChangeOnASelectedBoxIsOneStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.style.pickColour(red)
        sheet.settle()
        assertEquals(listOf(sheet.boxA.copy(colour = red)), sheet.saved())
        assertEquals(red, vm.text.style.ringedColour())
        assertEquals(sheet.black, vm.text.style.next.value.colour)
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value, "one step")
    }

    @Test fun aSliderDragIsOneStepWithTheFinalSize() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.setPageSpaces(mapOf(0 to 5f))
        vm.text.select(sheet.boxA.id)
        vm.text.style.startSizing()
        assertTrue(vm.text.busy, "the drag holds Undo")
        for (percent in listOf(105, 110, 115, 120, 150)) vm.text.style.sizeTo(percent)
        assertEquals(16.5f, vm.text.boxes.value.single().size, 0.001f, "live while dragging")
        assertEquals(listOf(sheet.boxA), sheet.saved(), "nothing saved mid-drag")
        vm.text.style.endSizing()
        assertFalse(vm.text.busy)
        sheet.settle()
        assertEquals(16.5f, sheet.saved().single().size, 0.001f)
        assertEquals(150, vm.text.style.shownPercent())
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value, "one step")
    }

    @Test fun withNoneSelectedTheNextBoxTakesFontColourAndSize() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.setPageSpaces(mapOf(1 to 5f))
        vm.text.style.setItalic(false)
        vm.text.style.pickColour(blue)
        vm.text.style.startSizing()
        vm.text.style.sizeTo(150)
        vm.text.style.endSizing()
        assertEquals(listOf(sheet.boxA), sheet.saved(), "no box changed")
        assertFalse(vm.canUndo.value, "no step")
        val placed = placeBox(sheet, vm)
        assertFalse(placed.italic)
        assertEquals(blue, placed.colour)
        assertEquals(16.5f, placed.size, 0.001f)
    }

    @Test fun aNewBoxAt100PercentIs2Point2StaffSpaces() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.setPageSpaces(mapOf(1 to 5f))
        assertEquals(11f, placeBox(sheet, vm).size, 0.001f)
    }

    @Test fun fontAndColourWhileTypingJoinTheTypingStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolcissimo"))
        vm.text.style.setItalic(false)
        vm.text.style.pickColour(red)
        assertEquals(sheet.boxA.copy(text = "dolcissimo", italic = false, colour = red), vm.text.typing.value!!.draft)
        vm.text.endTyping()
        sheet.settle()
        assertEquals(listOf(sheet.boxA.copy(text = "dolcissimo", italic = false, colour = red)), sheet.saved())
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value, "words and style are one step")
    }

    @Test fun sizeWhileTypingJoinsTheTypingStep() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.setPageSpaces(mapOf(0 to 5f))
        vm.text.startTyping(sheet.boxA)
        vm.text.editDraft(sheet.boxA.copy(text = "dolce e"))
        vm.text.style.startSizing()
        vm.text.style.sizeTo(150)
        vm.text.style.endSizing()
        vm.text.endTyping()
        sheet.settle()
        assertEquals(16.5f, sheet.saved().single().size, 0.001f)
        vm.undo()
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertFalse(vm.canUndo.value, "one step")
    }

    @Test fun aSheetOpensInBlackWithTheSettingsFontAt100Percent() = runTest {
        val italic = TextSheet(this).open().text.style.next.value
        assertEquals(NextBoxStyle(italic = true, colour = 0xFF000000.toInt(), percent = 100), italic)
        val regular = TextSheet(this, mapOf(TextSettings.defaultFont.key to TextSettings.REGULAR)).open()
        assertFalse(regular.text.style.next.value.italic)
    }

    @Test fun aFontPickedBeforeTheSettingLoadsWins() = runTest {
        val sheet = TextSheet(this, mapOf(TextSettings.defaultFont.key to TextSettings.REGULAR))
        val vm = sheet.open()
        vm.text.style.setItalic(true)
        sheet.settle()
        assertTrue(vm.text.style.next.value.italic)
    }

    @Test fun aBoxOutsideTheRangeShowsItsTrueSizeAndKeepsItUntilTheSliderMoves() = runTest {
        val sheet = TextSheet(this)
        sheet.dao.textBoxRows += sheet.row(sheet.boxA.copy(id = 2L, size = 30f))
        val vm = sheet.open()
        vm.setPageSpaces(mapOf(0 to 5f))
        vm.text.select(2L)
        assertEquals(273, vm.text.style.shownPercent())
        assertEquals(200, vm.text.style.knobPercent())
        vm.text.style.startSizing()
        vm.text.style.sizeTo(200)
        vm.text.style.endSizing()
        sheet.settle()
        assertEquals(30f, vm.text.boxes.value.single { it.id == 2L }.size, "unchanged until the slider moves")
        assertFalse(vm.canUndo.value)
        vm.text.style.startSizing()
        vm.text.style.sizeTo(195)
        vm.text.style.endSizing()
        assertEquals(21.45f, vm.text.boxes.value.single { it.id == 2L }.size, 0.001f)
    }

    @Test fun theRingShowsTheSelectedBoxsColourOrElseTheCurrentOne() = runTest {
        val sheet = TextSheet(this)
        sheet.dao.textBoxRows += sheet.row(sheet.boxA.copy(id = 2L, colour = brown))
        val vm = sheet.open()
        assertEquals(sheet.black, vm.text.style.ringedColour())
        vm.text.style.pickColour(blue)
        assertEquals(blue, vm.text.style.ringedColour())
        vm.text.select(sheet.boxA.id)
        assertEquals(sheet.black, vm.text.style.ringedColour())
        vm.text.select(2L)
        assertNull(vm.text.style.ringedColour(), "brown isn't in the palette")
    }

    @Test fun addColourRecoloursTheSelectedBox() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.select(sheet.boxA.id)
        vm.text.style.saveColour(Panel.AddColour, brown)
        sheet.settle()
        assertEquals(listOf(sheet.boxA.copy(colour = brown)), sheet.saved())
        assertTrue(brown in vm.text.style.palette.value.palette)
        assertEquals(sheet.black, vm.text.style.next.value.colour)
    }

    @Test fun editingTheRingedSwatchKeepsPlacedTextsColour() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.style.pickColour(red)
        vm.text.style.saveColour(Panel.EditColour(red), brown)
        sheet.settle()
        assertEquals(listOf(sheet.boxA), sheet.saved())
        assertEquals(brown, vm.text.style.next.value.colour)
        assertFalse(red in vm.text.style.palette.value.palette)
    }
}
