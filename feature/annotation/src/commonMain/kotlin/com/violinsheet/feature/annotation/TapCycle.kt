package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset

internal data class TapItem(val kind: Kind, val id: Long) {
    enum class Kind { Ink, Text, Symbol, Cover }
}

internal class TapCycle {
    private var last: Last? = null

    fun next(pageIndex: Int, at: Offset, near: Float, stack: List<TapItem>): TapItem? {
        val before = last?.takeIf { it.pageIndex == pageIndex && (at - it.at).getDistanceSquared() <= near * near }
        val lastIndex = before?.let { stack.indexOf(it.pick) } ?: -1
        val pick = if (stack.isEmpty()) null else stack[(lastIndex + 1) % stack.size]
        last = pick?.let { Last(pageIndex, at, it) }
        return pick
    }

    fun reset() {
        last = null
    }

    private class Last(val pageIndex: Int, val at: Offset, val pick: TapItem)
}
