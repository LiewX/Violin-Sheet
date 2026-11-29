package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.PageStaffSpaceRow
import com.violinsheet.core.data.symbol.SymbolScaleDao
import com.violinsheet.core.data.symbol.SymbolScaleRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope

/** In-memory stand-in for the Room DAO of staff spaces and Sheet factors. */
internal class FakeSymbolScaleDao : SymbolScaleDao {
    val spaces = mutableListOf<PageStaffSpaceRow>()
    var scale: Float? = null
    var loadsFail = false

    /** Set to hold the Sheet factor's load until it is completed. */
    var scaleGate: CompletableDeferred<Unit>? = null

    override suspend fun staffSpaces(sheetId: Long): List<PageStaffSpaceRow> {
        check(!loadsFail) { "disk I/O error" }
        return spaces.filter { it.sheetId == sheetId }
    }

    override suspend fun insertStaffSpace(row: PageStaffSpaceRow) {
        spaces.removeAll { it.sheetId == row.sheetId && it.pageIndex == row.pageIndex }
        spaces += row
    }

    override suspend fun symbolScale(sheetId: Long): Float? {
        scaleGate?.await()
        check(!loadsFail) { "disk I/O error" }
        return scale
    }

    override suspend fun setSymbolScale(sheetId: Long, scale: Float?) {
        this.scale = scale
    }

    fun saved(): Map<Int, Float?> = spaces.associate { it.pageIndex to it.staffSpace }
}

/** A Sheet with nothing stored yet, for tests that don't look at Symbol sizes. */
internal fun noScales(scope: CoroutineScope) = SymbolScaleRepository(FakeSymbolScaleDao(), scope)

/** A detector that finds no staff on any Page (every Page keeps the standard size). */
internal val NO_STAFF: suspend (Int, Size) -> Float? = { _, _ -> null }
