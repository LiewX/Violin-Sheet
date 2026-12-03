package com.violinsheet.feature.viewer

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntRect
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.violinsheet.core.data.settings.SettingDao
import com.violinsheet.core.data.settings.SettingValue
import com.violinsheet.core.data.settings.SettingsStore
import com.violinsheet.core.pdf.PdfDocument
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SheetCloseTest {
    private class FakeSettings : SettingDao {
        override fun observe(key: String) = flowOf<String?>(null)
        override suspend fun upsert(value: SettingValue) = Unit
        override suspend fun delete(key: String) = Unit
    }

    private class FakeDocument : PdfDocument {
        val renderDone = CompletableDeferred<Unit>()
        var closed = false
        var renderedAfterClose = false
        override val pageCount = 1
        override suspend fun pageSizes() = listOf(Size(200f, 300f))
        override suspend fun render(index: Int, width: Int, height: Int, area: IntRect): ImageBitmap {
            renderDone.await()
            if (closed) renderedAfterClose = true
            error("no bitmap in a unit test")
        }
        override fun close() {
            closed = true
        }
    }

    private val document = FakeDocument()
    private val store = ViewModelStore()

    @BeforeTest fun mainDispatcher() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): SheetViewModel {
        val factory = viewModelFactory { initializer { SheetViewModel(document, SettingsStore(FakeSettings(), backgroundScope)) } }
        return ViewModelProvider.create(store, factory)[SheetViewModel::class]
    }

    @Test fun closingWithNoSampleClosesThePdfAtOnce() = runTest {
        viewModel()
        store.clear()
        assertTrue(document.closed)
    }

    @Test fun closingDuringASampleKeepsThePdfOpenUntilItFinishes() = runTest {
        val vm = viewModel()
        var failures = 0
        launch { runCatching { vm.samplePaper(0, Size(200f, 300f), Rect(10f, 10f, 20f, 20f)) }.onFailure { failures++ } }
        runCurrent()
        store.clear()
        assertFalse(document.closed)
        document.renderDone.complete(Unit)
        runCurrent()
        assertFalse(document.renderedAfterClose)
        assertTrue(document.closed)
        assertEquals(1, failures)
    }
}
