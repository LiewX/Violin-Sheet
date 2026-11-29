package com.violinsheet.core.data.symbol

import com.violinsheet.core.data.OrderedWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred

/**
 * What sizes a Sheet's Symbols: each Page's detected staff space and the Sheet's own factor. Reads and writes run one at
 * a time, in the order asked, in [scope], which outlives any screen (as in SymbolRepository).
 */
class SymbolScaleRepository(private val dao: SymbolScaleDao, scope: CoroutineScope) {
    private val work = OrderedWork(scope)

    /** The Pages detected so far, by Page index: the staff space in Page points, or null for a Page with no staff. */
    suspend fun staffSpaces(sheetId: Long): Map<Int, Float?> = work.inOrder {
        dao.staffSpaces(sheetId).associate { it.pageIndex to it.staffSpace }
    }.await()

    /** Queues saving Page [pageIndex]'s detected [space] (null: no staff); replaces an earlier one. */
    fun saveStaffSpace(sheetId: Long, pageIndex: Int, space: Float?): Deferred<Unit> =
        work.inOrder { dao.insertStaffSpace(PageStaffSpaceRow(sheetId, pageIndex, space)) }

    /** The Sheet's factor on its Symbols' size (1 = 100%), or null if never set (100%). */
    suspend fun symbolScale(sheetId: Long): Float? = work.inOrder { dao.symbolScale(sheetId) }.await()

    /** Queues saving the Sheet's factor [scale] (null: back to 100%). */
    fun saveSymbolScale(sheetId: Long, scale: Float?): Deferred<Unit> =
        work.inOrder { dao.setSymbolScale(sheetId, scale) }
}
