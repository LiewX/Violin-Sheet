package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.data.ink.InkRepository
import com.violinsheet.core.ink.Eraser
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.Selection
import com.violinsheet.core.ink.SelectionFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class InkModeState(
    private val sheetId: Long,
    private val ink: InkRepository,
    private val history: UndoStack,
    tools: StateFlow<InkTools>,
    reselects: () -> Boolean,
    newStrokeId: () -> Long,
    private val watch: (Deferred<Unit>) -> Unit,
    tapCycle: TapCycle,
) {
    private val _strokes = MutableStateFlow(emptyList<InkStroke>())
    val strokes: StateFlow<List<InkStroke>> = _strokes.asStateFlow()

    /** Ids of strokes drawn while this Sheet is open: for those, memory wins over what the database load returns. */
    private val drawnHere = HashSet<Long>()

    val lasso = LassoSelection(
        _strokes, history, tools, reselects, { remove, add -> watch(ink.replace(sheetId, remove, add)) },
        { strokes, frame -> swapStrokes(out = strokes, into = emptyList(), frameOnRevert = frame) },
        newStrokeId, drawnHere, tapCycle,
    )
    val selection: StateFlow<Selection?> = lasso.selection

    /** Something has been copied, so Paste has something to do. */
    val canPaste: StateFlow<Boolean> = lasso.canPaste

    private val inkErasing = InkErasing(_strokes, newStrokeId, drawnHere) { out, into, places, cancelled ->
        val command = swapStrokes(out, into, places)
        if (cancelled) {
            command.revertOnScreen()
        } else {
            command.save(out.mapTo(HashSet()) { it.id }, into)
            history.record(command)
        }
    }

    val busy: Boolean get() = inkErasing.active || lasso.dragging

    fun load(scope: CoroutineScope) {
        scope.launch {
            // Strokes drawn before the saved ones load are kept, after them. One drawn here is left out of the load
            // even if already saved: it may have been undone since the load read it.
            val saved = ink.strokes(sheetId).filter { it.id !in drawnHere }
            _strokes.update { drawn -> saved + drawn }
            inkErasing.loaded(saved)
        }
    }

    /** One drawn stroke, as [parts]: one per Page it ran over (InkStroke.splitAtPages). One undo step takes them all. */
    fun addStrokes(parts: List<InkStroke>) {
        if (parts.isEmpty()) return
        parts.mapTo(drawnHere) { it.id }
        // A stroke finished (another pointer, or a lift lost) while an erase runs goes on top of the list the erase
        // started from too, so the erase's places stay right.
        inkErasing.drawn(parts)
        history.perform(swapStrokes(out = emptyList(), into = parts))
    }

    fun beginErase(eraser: Eraser) = inkErasing.begin(eraser)

    fun eraseAt(pageIndex: Int, at: Offset) = inkErasing.eraseAt(pageIndex, at)

    fun eraserOffPage() = inkErasing.offPage()

    fun endErase(cancelled: Boolean) = inkErasing.end(cancelled)

    private fun swapStrokes(
        out: List<InkStroke>,
        into: List<InkStroke>,
        outPlaces: Places<InkStroke>? = null,
        frameOnRevert: SelectionFrame? = null,
    ): SwapStrokes = SwapStrokes(
        _strokes, { ids, add -> watch(ink.replace(sheetId, ids.toList(), add)) }, { p, ids, f -> lasso.reselect(p, ids, f) },
        out, into, outPlaces, frameOnRevert,
    )
}
