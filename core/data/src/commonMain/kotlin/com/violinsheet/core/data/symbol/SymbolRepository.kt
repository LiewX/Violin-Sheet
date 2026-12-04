package com.violinsheet.core.data.symbol

import com.violinsheet.core.data.OrderedWork
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.data.text.TextBoxRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * A Sheet's Symbols, Covers and Text boxes. Every read and write runs one at a time, in the order asked, in [scope],
 * which outlives any screen (as in InkRepository). The stored kind is passed through unchanged, known or not.
 */
class SymbolRepository(private val dao: SymbolDao, scope: CoroutineScope) {
    private val work = OrderedWork(scope)

    private val heldSheets = MutableStateFlow(emptyList<Long>())

    // A Sheet reopened before its last step is queued would load without it, so its reads wait for the release.
    fun holdReads(sheetId: Long): () -> Unit {
        heldSheets.update { it + sheetId }
        return { heldSheets.update { it - sheetId } }
    }

    suspend fun symbols(sheetId: Long): List<Symbol> = readWhenReleased(sheetId) {
        dao.forSheet(sheetId).map { Symbol(it.id, it.pageIndex, it.kind, it.x, it.y, it.scale, it.colour, it.endX, it.endY, it.bend) }
    }

    suspend fun covers(sheetId: Long): List<Cover> = readWhenReleased(sheetId) {
        dao.coversForSheet(sheetId).map { Cover(it.id, it.pageIndex, it.left, it.top, it.right, it.bottom, it.colour) }
    }

    suspend fun textBoxes(sheetId: Long): List<TextBox> = readWhenReleased(sheetId) {
        dao.textBoxesForSheet(sheetId).map { TextBox(it.id, it.pageIndex, it.x, it.y, it.width, it.text, it.italic, it.size, it.colour, it.link) }
    }

    private suspend fun <T> readWhenReleased(sheetId: Long, read: suspend () -> T): T {
        heldSheets.first { sheetId !in it }
        return work.inOrder(read).await()
    }

    /**
     * Queues one write that deletes the Symbols [removeIds], then saves [add] (replacing any with the same id), all or
     * nothing. The result completes when it is done, or with the error. Saving the same Symbols again is harmless.
     */
    fun replace(
        sheetId: Long,
        removeIds: List<Long>,
        add: List<Symbol>,
        removeCoverIds: List<Long> = emptyList(),
        addCovers: List<Cover> = emptyList(),
    ): Deferred<Unit> {
        val rows = add.map { SymbolRow(it.id, sheetId, it.pageIndex, it.kind, it.x, it.y, it.scale, it.colour, it.endX, it.endY, it.bend) }
        val coverRows = addCovers.map { CoverRow(it.id, sheetId, it.pageIndex, it.left, it.top, it.right, it.bottom, it.colour) }
        return work.inOrder { dao.replaceEdit(removeIds, rows, removeCoverIds, coverRows) }
    }

    fun replaceTextBoxes(sheetId: Long, removeIds: List<Long>, add: List<TextBox>): Deferred<Unit> {
        val rows = add.map { TextBoxRow(it.id, sheetId, it.pageIndex, it.x, it.y, it.width, it.text, it.italic, it.size, it.colour, it.link) }
        return work.inOrder { dao.replaceTextBoxes(removeIds, rows) }
    }
}
