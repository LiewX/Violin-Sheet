package com.violinsheet.core.data.symbol

import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.data.text.TextBoxRow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SymbolRepositoryTest {
    /** In-memory stand-in for the Room DAO, matching its queries (insert replaces, Sheet delete cascades). */
    private class FakeSymbolDao : SymbolDao {
        val rows = mutableListOf<SymbolRow>()
        override suspend fun forSheet(sheetId: Long) = rows.filter { it.sheetId == sheetId }.sortedBy { it.id }
        override suspend fun insert(rows: List<SymbolRow>) {
            delay(10) // slower than a read, so a load not queued behind it would miss it
            val ids = rows.map { it.id }.toSet()
            this.rows.removeAll { it.id in ids } // REPLACE
            this.rows += rows
        }
        override suspend fun delete(ids: List<Long>) {
            rows.removeAll { it.id in ids }
        }

        override suspend fun idsOnOtherSheets(ids: List<Long>, sheetId: Long) =
            rows.filter { it.id in ids && it.sheetId != sheetId }.map { it.id }

        val coverRows = mutableListOf<CoverRow>()
        override suspend fun coversForSheet(sheetId: Long) = coverRows.filter { it.sheetId == sheetId }.sortedBy { it.id }
        override suspend fun insertCovers(rows: List<CoverRow>) {
            delay(10)
            val ids = rows.map { it.id }.toSet()
            coverRows.removeAll { it.id in ids }
            coverRows += rows
        }
        override suspend fun deleteCovers(ids: List<Long>) {
            coverRows.removeAll { it.id in ids }
        }
        override suspend fun coverIdsOnOtherSheets(ids: List<Long>, sheetId: Long) =
            coverRows.filter { it.id in ids && it.sheetId != sheetId }.map { it.id }

        val textBoxRows = mutableListOf<TextBoxRow>()
        override suspend fun textBoxesForSheet(sheetId: Long) = textBoxRows.filter { it.sheetId == sheetId }.sortedBy { it.id }
        override suspend fun insertTextBoxes(rows: List<TextBoxRow>) {
            delay(10)
            val ids = rows.map { it.id }.toSet()
            textBoxRows.removeAll { it.id in ids }
            textBoxRows += rows
        }
        override suspend fun deleteTextBoxes(ids: List<Long>) {
            textBoxRows.removeAll { it.id in ids }
        }
        override suspend fun textBoxIdsOnOtherSheets(ids: List<Long>, sheetId: Long) =
            textBoxRows.filter { it.id in ids && it.sheetId != sheetId }.map { it.id }

        fun deleteSheet(sheetId: Long) {
            rows.removeAll { it.sheetId == sheetId }
            coverRows.removeAll { it.sheetId == sheetId }
            textBoxRows.removeAll { it.sheetId == sheetId }
        }
    }

    private fun textBox(id: Long, width: Float? = null, link: String? = null, text: String = "dolce") =
        TextBox(id, pageIndex = 3, x = 15.5f, y = 220.25f, width, text, italic = true, size = 9.5f, colour = 0xFF1A237E.toInt(), link)

    private fun cover(id: Long, left: Float = 10f) = Cover(id, pageIndex = 2, left, 20.5f, left + 40f, 32.25f, 0xFFF3EBD8.toInt())

    private val dao = FakeSymbolDao()

    private fun symbol(id: Long, kind: String = "fingering.3") =
        Symbol(id, pageIndex = 1, kind = kind, x = 120.5f, y = 340.25f, colour = 0xFF000000.toInt())

    private fun TestScope.repository() = SymbolRepository(dao, backgroundScope)

    private fun SymbolRepository.add(sheetId: Long, symbol: Symbol) = replace(sheetId, emptyList(), listOf(symbol))

    @Test fun symbolRoundTripsWithItsLaterFieldsNull() = runTest {
        val repository = repository()
        repository.add(1, symbol(1)).await()
        val loaded = repository.symbols(1).single()
        assertEquals(Symbol(1, 1, "fingering.3", 120.5f, 340.25f, 1f, 0xFF000000.toInt(), null, null, null), loaded)
    }

    @Test fun symbolRoundTripsWithItsLaterFieldsSet() = runTest {
        val repository = repository()
        val slur = Symbol(7, 2, "slur", 10f, 20f, 1.5f, 0xFF112233.toInt(), endX = 90f, endY = 25f, bend = -12f)
        repository.add(1, slur)
        assertEquals(listOf(slur), repository.symbols(1))
    }

    @Test fun replaceDeletesAndInsertsInOneWrite() = runTest {
        val repository = repository()
        repository.add(1, symbol(1))
        repository.add(1, symbol(2))
        repository.replace(1, listOf(1), listOf(symbol(3))).await()
        assertEquals(listOf(2L, 3L), repository.symbols(1).map { it.id })
    }

    @Test fun savingTheSameSymbolAgainKeepsOneRow() = runTest {
        val repository = repository()
        repository.add(1, symbol(1))
        repository.add(1, symbol(1)).await()
        assertEquals(1, dao.rows.size)
    }

    @Test fun writesQueuedInQuickSuccessionLandInOrder() = runTest {
        val repository = repository()
        repository.add(1, symbol(1))
        repository.replace(1, listOf(1), emptyList())
        repository.add(1, symbol(1, "fingering.4"))
        assertEquals(listOf("fingering.4"), repository.symbols(1).map { it.kind })
    }

    @Test fun deletingTheSheetDeletesItsSymbols() = runTest {
        val repository = repository()
        repository.add(1, symbol(1))
        repository.add(2, symbol(2)).await()
        dao.deleteSheet(1)
        assertEquals(emptyList(), repository.symbols(1))
        assertEquals(listOf(2L), repository.symbols(2).map { it.id })
    }

    @Test fun unknownKindIsReturnedUnchanged() = runTest {
        val repository = repository()
        repository.add(1, symbol(1, "from.a.later.version"))
        assertEquals("from.a.later.version", repository.symbols(1).single().kind)
    }

    @Test fun coverRoundTrips() = runTest {
        val repository = repository()
        repository.replace(1, emptyList(), emptyList(), addCovers = listOf(cover(4))).await()
        assertEquals(listOf(cover(4)), repository.covers(1))
        assertEquals(emptyList(), repository.symbols(1))
    }

    @Test fun aStepWithSymbolsAndCoversIsOneWriteReadBackTogether() = runTest {
        val repository = repository()
        repository.add(1, symbol(1))
        repository.add(1, symbol(2))
        repository.replace(1, emptyList(), emptyList(), addCovers = listOf(cover(3)))
        repository.replace(1, listOf(1), emptyList(), removeCoverIds = listOf(3), addCovers = listOf(cover(3, left = 50f), cover(4)))
        assertEquals(listOf(2L), repository.symbols(1).map { it.id })
        assertEquals(listOf(cover(3, left = 50f), cover(4)), repository.covers(1))
    }

    @Test fun coverIdTakenByAnotherSheetFailsTheWholeStep() = runTest {
        val repository = repository()
        repository.replace(2, emptyList(), emptyList(), addCovers = listOf(cover(5))).await()
        val write = repository.replace(1, emptyList(), listOf(symbol(6)), addCovers = listOf(cover(5, left = 90f)))
        assertTrue(runCatching { write.await() }.isFailure)
        assertEquals(listOf(cover(5)), repository.covers(2))
        assertEquals(emptyList(), repository.symbols(1))
        assertEquals(emptyList(), repository.covers(1))
    }

    @Test fun deletingTheSheetDeletesItsCovers() = runTest {
        val repository = repository()
        repository.replace(1, emptyList(), emptyList(), addCovers = listOf(cover(1)))
        repository.replace(2, emptyList(), emptyList(), addCovers = listOf(cover(2))).await()
        dao.deleteSheet(1)
        assertEquals(emptyList(), repository.covers(1))
        assertEquals(listOf(2L), repository.covers(2).map { it.id })
    }

    @Test fun idTakenByAnotherSheetFailsInsteadOfReplacingIt() = runTest {
        val repository = repository()
        repository.add(2, symbol(5)).await()
        val write = repository.replace(1, emptyList(), listOf(symbol(5, "fingering.1")))
        assertTrue(runCatching { write.await() }.isFailure)
        assertEquals(listOf("fingering.3"), repository.symbols(2).map { it.kind })
        assertEquals(emptyList(), repository.symbols(1))
    }

    @Test fun readsOfAHeldSheetWaitForEveryReleaseAndOtherSheetsDont() = runTest {
        val repository = repository()
        val releaseFirst = repository.holdReads(1)
        val releaseSecond = repository.holdReads(1)
        val symbols = async { repository.symbols(1) }
        val covers = async { repository.covers(1) }
        assertTrue(repository.symbols(2).isEmpty())
        releaseFirst()
        runCurrent()
        assertFalse(symbols.isCompleted)
        assertFalse(covers.isCompleted)
        repository.replace(1, emptyList(), listOf(symbol(1)), emptyList(), listOf(cover(3)))
        releaseSecond()
        assertEquals(listOf(1L), symbols.await().map { it.id })
        assertEquals(listOf(3L), covers.await().map { it.id })
    }

    @Test fun textBoxRoundTripsWithWidthAndLinkNull() = runTest {
        val repository = repository()
        repository.replaceTextBoxes(1, emptyList(), listOf(textBox(4))).await()
        assertEquals(listOf(textBox(4)), repository.textBoxes(1))
        assertEquals(emptyList(), repository.symbols(1))
        assertEquals(emptyList(), repository.covers(1))
    }

    @Test fun textBoxRoundTripsWithWidthAndLinkSet() = runTest {
        val repository = repository()
        val box = textBox(4, width = 120.75f, link = "https://example.com/bowing", text = "poco a poco\ncresc.")
        repository.replaceTextBoxes(1, emptyList(), listOf(box)).await()
        assertEquals(listOf(box), repository.textBoxes(1))
    }

    @Test fun replaceTextBoxesDeletesAndAddsInOneWrite() = runTest {
        val repository = repository()
        repository.replaceTextBoxes(1, emptyList(), listOf(textBox(1), textBox(2), textBox(3)))
        repository.replaceTextBoxes(1, listOf(1, 3), listOf(textBox(2, text = "rit."), textBox(5)))
        assertEquals(listOf(textBox(2, text = "rit."), textBox(5)), repository.textBoxes(1))
    }

    @Test fun textBoxIdTakenByAnotherSheetIsRefusedAndNothingChanges() = runTest {
        val repository = repository()
        repository.replaceTextBoxes(2, emptyList(), listOf(textBox(5))).await()
        repository.replaceTextBoxes(1, emptyList(), listOf(textBox(7))).await()
        val write = repository.replaceTextBoxes(1, emptyList(), listOf(textBox(8), textBox(5, text = "mine")))
        assertTrue(runCatching { write.await() }.isFailure)
        assertEquals(listOf(textBox(5)), repository.textBoxes(2))
        assertEquals(listOf(textBox(7)), repository.textBoxes(1))
    }

    @Test fun deletingTheSheetDeletesItsTextBoxes() = runTest {
        val repository = repository()
        repository.replaceTextBoxes(1, emptyList(), listOf(textBox(1)))
        repository.replaceTextBoxes(2, emptyList(), listOf(textBox(2))).await()
        dao.deleteSheet(1)
        assertEquals(emptyList(), repository.textBoxes(1))
        assertEquals(listOf(2L), repository.textBoxes(2).map { it.id })
    }

    @Test fun textBoxReadOfAHeldSheetWaitsForTheRelease() = runTest {
        val repository = repository()
        val release = repository.holdReads(1)
        val boxes = async { repository.textBoxes(1) }
        runCurrent()
        assertFalse(boxes.isCompleted)
        repository.replaceTextBoxes(1, emptyList(), listOf(textBox(3)))
        release()
        assertEquals(listOf(3L), boxes.await().map { it.id })
    }
}
