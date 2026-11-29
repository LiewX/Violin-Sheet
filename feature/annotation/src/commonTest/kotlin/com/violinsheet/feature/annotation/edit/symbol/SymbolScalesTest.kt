package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.PageStaffSpaceRow
import com.violinsheet.core.data.symbol.SymbolScaleRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class SymbolScalesTest {
    private val sheetId = 3L
    private val pageSize = Size(595f, 842f)
    private val dao = FakeSymbolScaleDao()

    /** Page index → what detecting it gives; a Page missing here fails its detection. */
    private val results = mutableMapOf<Int, Float?>()
    private val detected = mutableListOf<Int>()

    /** Set to hold a detection until it is completed. */
    private var gate: CompletableDeferred<Unit>? = null

    private var spaces: Map<Int, Float>? = null
    private var scale: Float? = null

    private fun TestScope.scales(): SymbolScales {
        val scales = SymbolScales(
            sheetId, SymbolScaleRepository(dao, backgroundScope),
            detect = { page, size ->
                assertEquals(pageSize, size)
                detected += page
                gate?.await()
                if (page in results) results[page] else error("render failed")
            },
            scope = backgroundScope, onSpaces = { spaces = it }, onScale = { scale = it },
        )
        scales.start()
        return scales
    }

    private fun TestScope.settle() {
        advanceTimeBy(5_000)
        runCurrent()
    }

    private fun shown(vararg pages: Int) = pages.associateWith { pageSize }

    @Test fun storedPagesAreUsedWithoutDetecting() = runTest {
        dao.spaces += PageStaffSpaceRow(sheetId, 0, 6f)
        dao.spaces += PageStaffSpaceRow(sheetId, 1, null)
        val scales = scales()
        settle()
        scales.pagesShown(shown(0, 1))
        settle()
        assertEquals(emptyList(), detected)
        assertEquals(mapOf(0 to 6f), spaces)
    }

    @Test fun anUnknownPageIsDetectedOnceAndSaved() = runTest {
        results[2] = 7.5f
        val scales = scales()
        scales.pagesShown(shown(2))
        settle()
        scales.pagesShown(shown(1))
        scales.pagesShown(shown(2))
        settle()
        assertEquals(listOf(2), detected.filter { it == 2 })
        assertEquals(mapOf(2 to 7.5f), spaces)
        assertEquals(7.5f, dao.saved()[2])
    }

    @Test fun aPageWithNoStaffIsSavedAsNullAndKeepsTheStandardSize() = runTest {
        results[0] = null
        val scales = scales()
        scales.pagesShown(shown(0))
        settle()
        assertEquals(mapOf(0 to null), dao.saved())
        assertEquals(emptyMap(), spaces.orEmpty())
        assertEquals(5f, symbolSpace(spaces.orEmpty(), 1f, 0))
    }

    @Test fun aPageNoLongerShownBeforeItsTurnIsNotDetected() = runTest {
        results[0] = 6f
        results[1] = 6.5f
        gate = CompletableDeferred()
        val scales = scales()
        scales.pagesShown(shown(0, 1))
        settle()
        assertEquals(listOf(0), detected) // one at a time: Page 1 waits
        scales.pagesShown(shown(4))
        gate!!.complete(Unit)
        settle()
        assertEquals(listOf(0, 4), detected)
        assertEquals(mapOf(0 to 6f), dao.saved())
    }

    @Test fun fastFlippingDetectsOnlyThePageItRestsOn() = runTest {
        results[3] = 6f
        val scales = scales()
        for (page in 0..3) {
            scales.pagesShown(shown(page))
            advanceTimeBy(100)
        }
        settle()
        assertEquals(listOf(3), detected)
    }

    @Test fun aFailedDetectionIsNotSavedAndNotRetriedWhileOpen() = runTest {
        val scales = scales()
        scales.pagesShown(shown(5))
        settle()
        scales.pagesShown(shown(4))
        settle()
        scales.pagesShown(shown(5))
        settle()
        assertEquals(listOf(5, 4), detected)
        assertEquals(emptyMap(), dao.saved())
        assertEquals(emptyMap(), spaces.orEmpty())
    }

    @Test fun theSheetScaleLoads() = runTest {
        dao.scale = 1.5f
        scales()
        settle()
        assertEquals(1.5f, scale)
    }

    @Test fun aSheetWithoutAScaleLoadsOneHundredPercent() = runTest {
        scales()
        settle()
        assertEquals(1f, scale)
    }

    @Test fun aFailedLoadGivesOneHundredPercentAndStillDetects() = runTest {
        dao.loadsFail = true
        dao.scale = 1.5f
        results[0] = 6f
        val scales = scales()
        scales.pagesShown(shown(0))
        settle()
        assertEquals(1f, scale)
        assertEquals(mapOf(0 to 6f), spaces)
    }

    @Test fun detectionWaitsForTheStoredSpacesToLoad() = runTest {
        dao.spaces += PageStaffSpaceRow(sheetId, 0, 6f)
        val scales = scales()
        scales.pagesShown(shown(0)) // before the load has run
        settle()
        assertEquals(emptyList(), detected)
        assertEquals(mapOf(0 to 6f), spaces)
    }

    @Test fun savingAScaleStoresIt() = runTest {
        val scales = scales()
        settle()
        scales.save(1.2f)
        settle()
        assertEquals(1.2f, dao.scale)
    }

    @Test fun savingOneHundredPercentStoresNull() = runTest {
        dao.scale = 1.5f
        val scales = scales()
        settle()
        scales.save(1.0000001f)
        settle()
        assertEquals(null, dao.scale)
    }

    @Test fun aSavedScaleLoadsOnTheNextOpen() = runTest {
        scales().save(0.5f)
        settle()
        scale = null
        scales()
        settle()
        assertEquals(0.5f, scale)
    }

    @Test fun theSliderValueSnapsToFivePercentSteps() {
        assertEquals(1.25f, snapSymbolScale(1.23f))
        assertEquals(1.2f, snapSymbolScale(1.22f))
        assertEquals(1.2f, snapSymbolScale(1.2000001f))
        assertEquals(1f, snapSymbolScale(0.99f))
    }

    @Test fun theSliderValueIsClampedToFiftyToTwoHundredPercent() {
        assertEquals(0.5f, snapSymbolScale(0.3f))
        assertEquals(2f, snapSymbolScale(2.4f))
        assertEquals(0.5f, snapSymbolScale(0.5f))
        assertEquals(2f, snapSymbolScale(2f))
    }

    @Test fun theLabelShowsWholePercent() {
        assertEquals("100 %", symbolScaleLabel(1f))
        assertEquals("120 %", symbolScaleLabel(1.2f))
        assertEquals("55 %", symbolScaleLabel(0.55f))
    }
}
