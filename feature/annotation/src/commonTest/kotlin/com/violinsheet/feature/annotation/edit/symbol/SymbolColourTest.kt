package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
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
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EditSettings
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.Panel
import com.violinsheet.feature.annotation.edit.Mode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** The Symbol palette (SymbolPalette) and the colour Symbols are placed in and recoloured to (#14 part 1). */
@OptIn(ExperimentalCoroutinesApi::class)
class SymbolColourTest {
    private val default = EditSettings.symbolPalette.default
    private val black = default[0]
    private val blue = default[1]
    private val red = default[2]
    private val brown = 0xFF6D4C41.toInt()

    @Test fun startsOnThePalettesFirstColour() {
        assertEquals(default, SymbolPalette().palette)
        assertEquals(black, SymbolPalette().current)
    }

    @Test fun addingANewColourAppendsAndSelectsIt() {
        val added = SymbolPalette().added(brown)
        assertEquals(default + brown, added.palette)
        assertEquals(brown, added.current)
    }

    @Test fun addingAColourAlreadyThereKeepsOneSwatchAndSelectsIt() {
        val added = SymbolPalette().added(blue)
        assertEquals(default, added.palette)
        assertEquals(blue, added.current)
    }

    @Test fun replacingAColourKeepsItsPlaceAndSelectsTheNewOne() {
        val replaced = SymbolPalette().replaced(blue, brown)
        assertEquals(listOf(black, brown, red), replaced.palette)
        assertEquals(brown, replaced.current)
    }

    @Test fun replacingWithAnotherSwatchMergesThem() {
        val replaced = SymbolPalette().replaced(blue, black)
        assertEquals(listOf(black, red), replaced.palette)
        assertEquals(black, replaced.current)
    }

    @Test fun theCurrentColourFallsBackToTheFirstWhenItLeavesThePalette() {
        assertEquals(black, SymbolPalette(default, picked = brown).current)
    }

    @Test fun savingFromEditReplacesAndFromAddAdds() {
        assertEquals(listOf(black, brown, red), SymbolPalette().saved(Panel.EditColour(blue), brown).palette)
        assertEquals(default + brown, SymbolPalette().saved(Panel.AddColour, brown).palette)
        assertEquals(SymbolPalette(), SymbolPalette().saved(Panel.SymbolPalette, brown))
    }

    private class NoInk : InkDao {
        override suspend fun forSheet(sheetId: Long) = emptyList<InkStrokeRow>()
        override suspend fun insert(rows: List<InkStrokeRow>) = Unit
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) = emptyList<Long>()
    }

    private class FakeSettings(val stored: MutableMap<String, String> = mutableMapOf()) : SettingDao {
        override fun observe(key: String) = flowOf(stored[key])
        override suspend fun upsert(value: SettingValue) { stored[value.key] = value.value }
        override suspend fun delete(key: String) { stored.remove(key) }
    }

    private var settingDao = FakeSettings()

    private val pageSize = Size(200f, 300f)
    private val symbolDao = FakeSymbolDao()
    private var nextId = 100L

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private fun TestScope.editing(loaded: Boolean = true): AnnotationViewModel {
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    7L, InkRepository(NoInk(), backgroundScope), SymbolRepository(symbolDao, backgroundScope),
                    SettingsStore(settingDao, backgroundScope), EraserMemory(),
                    noScales(backgroundScope), NO_STAFF,
                ) { nextId++ }
            }
        }
        val vm = ViewModelProvider.create(ViewModelStore(), factory)[AnnotationViewModel::class]
        if (loaded) settle()
        vm.onVisiblePages(mapOf(0 to pageSize))
        vm.setMode(Mode.Edit)
        return vm
    }

    private fun AnnotationViewModel.place(at: Offset) {
        edit.penDown(0, at, pageSize, 2f, FrameHit.Outside)
        edit.penUp(at, moved = false, cancelled = false)
    }

    @Test fun aPlacementUsesTheCurrentColour() = runTest {
        val vm = editing()
        vm.place(Offset(50f, 60f))
        assertEquals(black, vm.symbols.value.single().colour)
        vm.clearSelection()
        vm.pickSymbolColour(blue)
        vm.place(Offset(120f, 60f))
        settle()
        assertEquals(listOf(black, blue), vm.symbols.value.map { it.colour })
    }

    @Test fun pickingAColourRecoloursTheSelectedSymbolAsOneUndoStep() = runTest {
        val vm = editing()
        vm.pickSymbolColour(blue)
        vm.place(Offset(50f, 60f))
        vm.pickSymbolColour(black)
        settle()
        assertEquals(black, vm.symbols.value.single().colour)
        vm.undo()
        assertEquals(blue, vm.symbols.value.single().colour)
    }

    @Test fun addingAColourSetsItAndRecoloursTheSelectedSymbol() = runTest {
        val vm = editing()
        vm.place(Offset(50f, 60f))
        vm.saveSymbolColour(Panel.AddColour, brown)
        settle()
        assertEquals(default + brown, vm.symbolColour.value.palette)
        assertEquals(brown, vm.symbolColour.value.current)
        assertEquals(brown, vm.symbols.value.single().colour)
    }

    private fun store(palette: List<Int>) {
        settingDao = FakeSettings(mutableMapOf(EditSettings.symbolPalette.key to EditSettings.symbolPalette.encode(palette)))
    }

    @Test fun theStoredPaletteIsTheDefaultAndItsFirstColourIsPlaced() = runTest {
        store(listOf(blue, black))
        val vm = editing()
        assertEquals(listOf(blue, black), vm.symbolColour.value.palette)
        assertEquals(blue, vm.symbolColour.value.current)
        vm.place(Offset(50f, 60f))
        assertEquals(blue, vm.symbols.value.single().colour)
    }

    @Test fun aPickBeforeTheLoadKeepsTheStoredPalette() = runTest {
        store(listOf(blue, black))
        val vm = editing(loaded = false)
        vm.pickSymbolColour(black)
        settle()
        assertEquals(listOf(blue, black), vm.symbolColour.value.palette)
        assertEquals(black, vm.symbolColour.value.current)
    }

    @Test fun addingAColourSavesThePalette() = runTest {
        store(listOf(blue, black))
        val vm = editing()
        vm.saveSymbolColour(Panel.AddColour, brown)
        settle()
        assertEquals(EditSettings.symbolPalette.encode(listOf(blue, black, brown)), settingDao.stored[EditSettings.symbolPalette.key])
    }

    @Test fun editingAColourLeavesPlacedSymbolsAlone() = runTest {
        val vm = editing()
        vm.place(Offset(50f, 60f))
        vm.saveSymbolColour(Panel.EditColour(black), brown)
        settle()
        assertEquals(listOf(brown, blue, red), vm.symbolColour.value.palette)
        assertEquals(black, vm.symbols.value.single().colour)
    }
}
