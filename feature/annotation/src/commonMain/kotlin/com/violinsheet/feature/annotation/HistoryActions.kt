package com.violinsheet.feature.annotation

import com.violinsheet.feature.annotation.text.TextModeState

internal class HistoryActions(
    private val history: UndoStack,
    private val all: AllTarget,
    private val clipboard: Clipboard,
    private val inkState: InkModeState,
    private val editState: EditModeState,
    private val text: TextModeState,
    private val gestureRunning: () -> Boolean,
) {
    private val lasso get() = inkState.lasso

    fun paste() {
        // Like undo: a paste waits for the pen to lift, as an erase or a drag in progress is not in the history yet.
        if (gestureRunning()) return
        if (clipboard.canPaste.value) {
            lasso.clearSelection()
            editState.clearSelection()
            text.lasso.clear()
        }
        clipboard.paste()
    }

    // Undo and redo wait for the pen to lift: an erase or a drag in progress is not in the history yet.
    fun undo() {
        if (gestureRunning()) return
        // After a slur's or hairpin's first tap, or on a new Text box with no words, Undo only drops it (all.clear does).
        val cancelsFirstTap = editState.slurStart.value != null || text.typing.value?.dropsOnly == true
        all.clear()
        if (!cancelsFirstTap) all.reselectAfter(history::undo)
    }

    fun redo() {
        if (gestureRunning()) return
        all.clear()
        all.reselectAfter(history::redo)
    }
}
