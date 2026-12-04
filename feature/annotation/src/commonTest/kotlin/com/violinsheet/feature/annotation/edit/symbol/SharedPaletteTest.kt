package com.violinsheet.feature.annotation.edit.symbol

import com.violinsheet.feature.annotation.EditSettings
import com.violinsheet.feature.annotation.Panel
import com.violinsheet.feature.annotation.text.TextSheet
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
import kotlin.test.assertSame

@OptIn(ExperimentalCoroutinesApi::class)
class SharedPaletteTest {
    private val default = EditSettings.symbolPalette.default
    private val black = default[0]
    private val blue = default[1]
    private val red = default[2]
    private val brown = 0xFF6D4C41.toInt()
    private val green = 0xFF2E7D32.toInt()

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test fun textAndSymbolsShareOnePalette() = runTest {
        val vm = TextSheet(this).open()
        assertSame(vm.symbolColour, vm.text.style.palette)
    }

    @Test fun coloursAddedByEitherToolShowInBothAndNoneIsLost() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.pickSymbolColour(blue)
        vm.text.style.saveColour(Panel.AddColour, brown)
        vm.saveSymbolColour(Panel.AddColour, green)
        vm.text.style.saveColour(Panel.AddColour, 0xFF00897B.toInt())
        sheet.settle()
        assertEquals(default + listOf(brown, green, 0xFF00897B.toInt()), vm.symbolColour.value.palette)
        assertEquals(vm.symbolColour.value.palette, vm.text.style.palette.value.palette)
        assertEquals(green, vm.symbolColour.value.current, "only the Symbol tool's own add moves its pick")
    }

    @Test fun aTextAddKeepsTheSymbolToolsPick() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.pickSymbolColour(red)
        vm.text.style.saveColour(Panel.AddColour, brown)
        assertEquals(red, vm.symbolColour.value.current)
        vm.text.style.saveColour(Panel.EditColour(blue), green)
        assertEquals(red, vm.symbolColour.value.current)
        assertEquals(listOf(black, green, red, brown), vm.symbolColour.value.palette)
    }

    @Test fun editingTheSwatchTheSymbolToolPickedMovesItsPick() = runTest {
        val sheet = TextSheet(this)
        val vm = sheet.open()
        vm.pickSymbolColour(red)
        vm.text.style.saveColour(Panel.EditColour(red), brown)
        assertEquals(brown, vm.symbolColour.value.current)
        assertEquals(listOf(black, blue, brown), vm.symbolColour.value.palette)
    }
}
