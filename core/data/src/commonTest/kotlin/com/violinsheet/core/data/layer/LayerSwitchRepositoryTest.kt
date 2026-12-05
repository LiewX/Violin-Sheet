package com.violinsheet.core.data.layer

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LayerSwitchRepositoryTest {
    private class FakeLayerSwitchDao : LayerSwitchDao {
        val masks = mutableMapOf<Long, Int>(1L to 0, 2L to 0)

        override suspend fun hiddenLayers(sheetId: Long) = masks[sheetId]

        override suspend fun setHiddenLayers(sheetId: Long, mask: Int) {
            delay(10)
            if (sheetId in masks) masks[sheetId] = mask
        }
    }

    private val dao = FakeLayerSwitchDao()

    private fun TestScope.repository() = LayerSwitchRepository(dao, backgroundScope)

    @Test fun aMissingSheetLoadsZero() = runTest {
        assertEquals(0, repository().hiddenLayers(99))
    }

    @Test fun aMaskRoundTrips() = runTest {
        val repository = repository()
        repository.saveHiddenLayers(1, 5)
        assertEquals(5, repository.hiddenLayers(1))
    }

    @Test fun twoSavesInARowLandInOrder() = runTest {
        val repository = repository()
        repository.saveHiddenLayers(1, 5)
        repository.saveHiddenLayers(1, 2)
        assertEquals(2, repository.hiddenLayers(1))
    }

    @Test fun aSaveForOneSheetLeavesTheOtherAlone() = runTest {
        val repository = repository()
        repository.saveHiddenLayers(1, 7)
        assertEquals(0, repository.hiddenLayers(2))
    }

    @Test fun aSaveForAMissingSheetChangesNothing() = runTest {
        val repository = repository()
        repository.saveHiddenLayers(99, 3).await()
        assertEquals(0, repository.hiddenLayers(99))
        assertEquals(0, repository.hiddenLayers(1))
    }
}
