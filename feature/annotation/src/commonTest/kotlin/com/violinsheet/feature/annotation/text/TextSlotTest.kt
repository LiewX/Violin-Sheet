package com.violinsheet.feature.annotation.text

import com.violinsheet.feature.annotation.EditSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
class TextSlotTest {
    private val red = EditSettings.symbolPalette.default[2]
    private val brown = 0xFF6D4C41.toInt()

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test fun withNothingSelectedTheSlotShowsTheNextBoxStyle() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        val shown = vm.text.slotState().first()
        assertTrue(shown.italic)
        assertEquals(sheet.black, shown.colour)
        assertEquals(sheet.black, shown.ringed)
        assertEquals(EditSettings.symbolPalette.default, shown.palette)
        assertFalse(shown.hasSelection, "Delete is off")
        vm.text.style.setItalic(false)
        vm.text.style.pickColour(red)
        val picked = vm.text.slotState().first()
        assertFalse(picked.italic)
        assertEquals(red, picked.ringed)
    }

    @Test fun aSelectedBoxShowsItsOwnStyleAndTurnsDeleteOn() = runTest {
        val sheet = TextSheet(this)
        sheet.dao.textBoxRows += sheet.row(sheet.boxA.copy(id = 2L, italic = false, colour = brown))
        val vm = sheet.open()
        vm.text.select(2L)
        val shown = vm.text.slotState().first()
        assertFalse(shown.italic)
        assertEquals(brown, shown.colour)
        assertNull(shown.ringed, "brown isn't in the palette")
        assertTrue(shown.hasSelection)
    }

    @Test fun whileTypingTheSlotFollowsTheDraft() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.text.startTyping(sheet.boxA)
        vm.text.style.pickColour(red)
        vm.text.style.setItalic(!sheet.boxA.italic)
        val shown = vm.text.slotState().first()
        assertEquals(!sheet.boxA.italic, shown.italic)
        assertEquals(red, shown.colour)
        assertEquals(red, shown.ringed)
        assertTrue(shown.hasSelection)
    }

    @Test fun theLinkFollowsTheSelectedBoxAndIsGoneWithoutSelection() = runTest {
        val sheet = TextSheet(this)
        sheet.dao.textBoxRows += sheet.row(sheet.boxA.copy(id = 2L, link = "https://example.com"))
        val vm = sheet.open()
        val none = vm.text.slotState().first()
        assertFalse(none.hasSelection, "Link is off")
        assertNull(none.link)
        vm.text.select(2L)
        assertEquals("https://example.com", vm.text.slotState().first().link)
        vm.text.links.remove()
        assertNull(vm.text.slotState().first().link)
    }
}
