package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.ink.Eraser
import com.violinsheet.feature.annotation.edit.EditInput

internal class TargetErasing(
    private val history: UndoStack,
    private val inkState: InkModeState,
    private val editState: EditModeState,
    private val allTarget: () -> Boolean,
) {
    private var gesture: Gesture? = null

    private class Gesture(val all: Boolean, val reach: Float)

    fun begin(eraser: Eraser) {
        gesture = null
        if (history.groupOpen) return
        val all = allTarget()
        inkState.beginErase(eraser)
        if (all) editState.beginSymbolErase()
        gesture = Gesture(all, eraser.size / 2)
    }

    fun at(pageIndex: Int, at: Offset) {
        val gesture = gesture ?: return
        inkState.eraseAt(pageIndex, at)
        if (gesture.all) editState.edit.eraseAt(pageIndex, at, gesture.reach)
    }

    fun offPage() {
        val gesture = gesture ?: return
        inkState.eraserOffPage()
        if (gesture.all) editState.edit.eraserOffPage()
    }

    fun end(cancelled: Boolean) {
        val gesture = gesture ?: return
        this.gesture = null
        if (!gesture.all) return inkState.endErase(cancelled)
        history.together {
            inkState.endErase(cancelled)
            editState.edit.endErase(cancelled)
        }
    }

    fun editInput(eraser: () -> Eraser, clearAll: () -> Unit): EditInput = object : EditInput by editState.edit {
        private var all = false

        override fun beginErase() {
            all = allTarget()
            if (!all) return editState.edit.beginErase()
            if (!history.groupOpen) clearAll()
            begin(eraser())
        }

        override fun eraseAt(pageIndex: Int, point: Offset, reach: Float) =
            if (all) at(pageIndex, point) else editState.edit.eraseAt(pageIndex, point, reach)

        override fun eraserOffPage() = if (all) offPage() else editState.edit.eraserOffPage()

        override fun endErase(cancelled: Boolean) = if (all) end(cancelled) else editState.edit.endErase(cancelled)
    }
}
