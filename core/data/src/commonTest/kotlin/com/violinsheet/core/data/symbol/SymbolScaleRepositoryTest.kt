package com.violinsheet.core.data.symbol

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SymbolScaleRepositoryTest {
    /** In-memory stand-in for the Room DAO, matching its queries (insert replaces, Sheet delete cascades). */
    private class FakeSymbolScaleDao : SymbolScaleDao {
        val spaces = mutableListOf<PageStaffSpaceRow>()
        val scales = mutableMapOf<Long, Float?>(1L to null, 2L to null)

        override suspend fun staffSpaces(sheetId: Long) = spaces.filter { it.sheetId == sheetId }

        override suspend fun insertStaffSpace(row: PageStaffSpaceRow) {
            delay(10) // slower than a read, so a load not queued behind it would miss it
            check(row.sheetId in scales) { "FOREIGN KEY constraint failed" }
            spaces.removeAll { it.sheetId == row.sheetId && it.pageIndex == row.pageIndex } // REPLACE
            spaces += row
        }

        override suspend fun symbolScale(sheetId: Long) = scales[sheetId]

        override suspend fun setSymbolScale(sheetId: Long, scale: Float?) {
            delay(10)
            if (sheetId in scales) scales[sheetId] = scale
        }

        /** What the foreign key's ON DELETE CASCADE does when the Sheet row goes. */
        fun deleteSheet(sheetId: Long) {
            scales.remove(sheetId)
            spaces.removeAll { it.sheetId == sheetId }
        }
    }

    private val dao = FakeSymbolScaleDao()

    private fun TestScope.repository() = SymbolScaleRepository(dao, backgroundScope)

    @Test fun staffSpacesRoundTripIncludingAPageWithNoStaff() = runTest {
        val repository = repository()
        repository.saveStaffSpace(1, 0, 6.5f)
        repository.saveStaffSpace(1, 1, null)
        assertEquals(mapOf(0 to 6.5f, 1 to null), repository.staffSpaces(1))
    }

    @Test fun savingAPageAgainReplacesItsSpace() = runTest {
        val repository = repository()
        repository.saveStaffSpace(1, 0, 6.5f)
        repository.saveStaffSpace(1, 0, 7f)
        assertEquals(mapOf(0 to 7f), repository.staffSpaces(1))
    }

    @Test fun staffSpacesAreKeptPerSheet() = runTest {
        val repository = repository()
        repository.saveStaffSpace(1, 0, 6.5f)
        repository.saveStaffSpace(2, 0, 4f)
        assertEquals(mapOf(0 to 4f), repository.staffSpaces(2))
    }

    @Test fun aSheetWithoutAScaleLoadsNull() = runTest {
        assertNull(repository().symbolScale(1))
    }

    @Test fun symbolScaleRoundTrips() = runTest {
        val repository = repository()
        repository.saveSymbolScale(1, 1.5f)
        assertEquals(1.5f, repository.symbolScale(1))
        assertNull(repository.symbolScale(2))
    }

    // The fake DAO does the cascade itself: this pins the repository's reads after a delete. On the device the
    // `ON DELETE CASCADE` foreign key in schemas/.../8.json is what removes the rows.
    @Test fun deletingASheetDeletesItsStaffSpaces() = runTest {
        val repository = repository()
        repository.saveStaffSpace(1, 0, 6.5f)
        repository.saveStaffSpace(2, 0, 4f).await()
        dao.deleteSheet(1)
        assertEquals(emptyMap(), repository.staffSpaces(1))
        assertEquals(mapOf(0 to 4f), repository.staffSpaces(2))
    }

    @Test fun aSaveForADeletedSheetFailsInItsResultOnly() = runTest {
        val repository = repository()
        dao.deleteSheet(1)
        val failed = runCatching { repository.saveStaffSpace(1, 0, 6.5f).await() }
        assertEquals(true, failed.isFailure)
        repository.saveStaffSpace(2, 0, 4f)
        assertEquals(mapOf(0 to 4f), repository.staffSpaces(2))
    }
}
