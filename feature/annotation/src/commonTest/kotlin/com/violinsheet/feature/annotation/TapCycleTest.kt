package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TapCycleTest {
    private val symbol = TapItem(TapItem.Kind.Symbol, 3)
    private val upper = TapItem(TapItem.Kind.Cover, 2)
    private val lower = TapItem(TapItem.Kind.Cover, 1)
    private val stack = listOf(symbol, upper, lower)
    private val at = Offset(50f, 50f)
    private val cycle = TapCycle()

    private fun tap(point: Offset = at, page: Int = 0, items: List<TapItem> = stack) = cycle.next(page, point, 8f, items)

    @Test fun tapsGoDownTheStackAndWrap() {
        assertEquals(listOf(symbol, upper, lower, symbol, upper), List(5) { tap() })
    }

    @Test fun oneItemIsPickedAgain() {
        assertEquals(listOf(lower, lower), List(2) { tap(items = listOf(lower)) })
    }

    @Test fun aTapWithinNearContinuesAndOneBeyondStartsAtTheTop() {
        tap()
        assertEquals(upper, tap(Offset(57.9f, 50f)))
        cycle.reset()
        tap()
        assertEquals(symbol, tap(Offset(58.1f, 50f)))
    }

    @Test fun nearIsMeasuredFromTheLastTap() {
        tap()
        tap(Offset(56f, 50f))
        assertEquals(lower, tap(Offset(62f, 50f)))
    }

    @Test fun anotherPageStartsAtTheTop() {
        tap()
        assertEquals(symbol, tap(page = 1))
    }

    @Test fun aPickNoLongerInTheStackStartsAtTheTop() {
        tap()
        assertEquals(upper, tap(items = listOf(upper, lower)))
    }

    @Test fun theSameIdOfAnotherKindIsAnotherItem() {
        val cover = TapItem(TapItem.Kind.Cover, 3)
        assertEquals(listOf(symbol, cover), List(2) { tap(items = listOf(symbol, cover)) })
    }

    @Test fun aTextBoxWithTheSameIdAsAStrokeIsAnotherItem() {
        val ink = TapItem(TapItem.Kind.Ink, 3)
        val text = TapItem(TapItem.Kind.Text, 3)
        assertEquals(listOf(ink, text, symbol, ink), List(4) { tap(items = listOf(ink, text, symbol)) })
    }

    @Test fun anEmptyStackPicksNothingAndResets() {
        tap()
        assertNull(tap(items = emptyList()))
        assertEquals(symbol, tap())
    }

    @Test fun resetStartsAtTheTop() {
        tap()
        cycle.reset()
        assertEquals(symbol, tap())
    }
}
