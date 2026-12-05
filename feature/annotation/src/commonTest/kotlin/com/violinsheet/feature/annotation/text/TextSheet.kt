package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Size
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.violinsheet.core.data.ink.InkDao
import com.violinsheet.core.data.ink.InkRepository
import com.violinsheet.core.data.ink.InkStrokeRow
import com.violinsheet.core.data.layer.LayerSwitchStore
import com.violinsheet.core.data.settings.SettingDao
import com.violinsheet.core.data.settings.SettingValue
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.data.symbol.SymbolRepository
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.data.text.TextBoxRow
import com.violinsheet.feature.annotation.AnnotationViewModel
import com.violinsheet.feature.annotation.EraserMemory
import com.violinsheet.feature.annotation.Tool
import com.violinsheet.feature.annotation.edit.symbol.FakeSymbolDao
import com.violinsheet.feature.annotation.edit.symbol.NO_STAFF
import com.violinsheet.feature.annotation.edit.symbol.noScales
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent

@OptIn(ExperimentalCoroutinesApi::class)
internal class TextSheet(private val scope: TestScope, private val stored: Map<String, String> = emptyMap()) {
    private class FakeInkDao : InkDao {
        override suspend fun forSheet(sheetId: Long) = emptyList<InkStrokeRow>()
        override suspend fun insert(rows: List<InkStrokeRow>) = Unit
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) = emptyList<Long>()
    }

    private class FakeSettings(private val stored: Map<String, String>) : SettingDao {
        override fun observe(key: String) = flowOf(stored[key])
        override suspend fun upsert(value: SettingValue) = Unit
        override suspend fun delete(key: String) = Unit
    }

    val sheetId = 7L
    val dao = FakeSymbolDao()
    val repository = SymbolRepository(dao, scope.backgroundScope)
    val pageSize = Size(200f, 300f)
    val black = 0xFF000000.toInt()
    val boxA = TextBox(1L, 0, 20f, 30f, null, "dolce", true, 9f, black)
    val store = ViewModelStore()

    fun row(box: TextBox) =
        TextBoxRow(box.id, sheetId, box.pageIndex, box.x, box.y, box.width, box.text, box.italic, box.size, box.colour, box.link)

    fun saved() = dao.textBoxRows.sortedBy { it.id }.map {
        TextBox(it.id, it.pageIndex, it.x, it.y, it.width, it.text, it.italic, it.size, it.colour, it.link)
    }

    fun settle() {
        scope.advanceTimeBy(1_000)
        scope.runCurrent()
    }

    fun open(layerStore: LayerSwitchStore? = null): AnnotationViewModel {
        dao.textBoxRows += row(boxA)
        val factory = viewModelFactory {
            initializer {
                AnnotationViewModel(
                    sheetId, InkRepository(FakeInkDao(), scope.backgroundScope), repository,
                    SettingsStore(FakeSettings(stored),scope.backgroundScope), EraserMemory(), noScales(scope.backgroundScope), NO_STAFF,
                    layerStore = layerStore,
                )
            }
        }
        val vm = ViewModelProvider.create(store, factory)[AnnotationViewModel::class]
        settle()
        vm.onVisiblePages(mapOf(0 to pageSize, 1 to pageSize))
        vm.pickTool(Tool.Text)
        return vm
    }
}
