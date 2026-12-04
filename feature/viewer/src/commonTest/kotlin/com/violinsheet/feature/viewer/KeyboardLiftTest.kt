package com.violinsheet.feature.viewer

import androidx.compose.ui.geometry.Rect
import kotlin.test.Test
import kotlin.test.assertEquals

class KeyboardLiftTest {
    private val margin = 16f * 2.125f
    private val keyboard = 800f

    private fun line(top: Float, bottom: Float) = Rect(100f, top, 400f, bottom)

    @Test
    fun lineAlreadyAboveTheToolbarNeedsNoLift() {
        assertEquals(0f, keyboardLift(line(960f, 1000f), toolbarTop = 1200f, viewportTop = 0f, margin, keyboard))
    }

    @Test
    fun lineBehindTheToolbarLiftsItsBottomToTheMargin() {
        assertEquals(100f, keyboardLift(line(1160f, 1200f), toolbarTop = 1134f, viewportTop = 0f, margin, keyboard))
    }

    @Test
    fun lineTallerThanTheSpaceKeepsItsTopOnScreen() {
        assertEquals(602f, keyboardLift(line(700f, 1200f), toolbarTop = 500f, viewportTop = 64f, margin, keyboard))
    }

    @Test
    fun noKeyboardHeightGivesNoLift() {
        assertEquals(0f, keyboardLift(line(1160f, 1200f), toolbarTop = 1134f, viewportTop = 0f, margin, imeHeight = 0f))
    }

    @Test
    fun lineExactlyAtTheMarginNeedsNoLift() {
        assertEquals(0f, keyboardLift(line(1060f, 1100f), toolbarTop = 1134f, viewportTop = 0f, margin, keyboard))
    }

    @Test
    fun lineWhoseTopIsAlreadyAboveTheTopMarginIsNotPushedDown() {
        assertEquals(0f, keyboardLift(line(50f, 1200f), toolbarTop = 500f, viewportTop = 64f, margin, keyboard))
    }
}
