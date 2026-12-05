package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ToolPanelStateTest {
    private val inside = Offset(500f, 1500f)
    private val outside = Offset(500f, 400f)

    private fun openPanel() = ToolPanelState().apply {
        toggle(Panel.AddColour, 0xFF000000.toInt())
        bounds = Rect(0f, 1400f, 1000f, 1600f)
    }

    /** A pressed pointer: [down] just went down in this event, else it was already down. */
    private fun change(id: Long, type: PointerType, at: Offset, down: Boolean) =
        PointerInputChange(
            id = PointerId(id), uptimeMillis = 1_000, position = at, pressed = true,
            previousUptimeMillis = 990, previousPosition = at, previousPressed = !down,
            isInitiallyConsumed = false, type = type,
        )

    @Test fun fingerTapClosesAnOpenPanelOnly() {
        val panel = openPanel()
        assertTrue(panel.fingerTapped())
        assertNull(panel.open)
    }

    @Test fun fingerTapWithNoPanelOpenIsLeftToTheSheet() = assertFalse(ToolPanelState().fingerTapped())

    @Test fun edgeTapNotTypingIsLeftToTheTurnWithThePanelOpen() {
        val panel = openPanel()
        assertFalse(panel.fingerTapped(atEdge = true, typing = false))
        assertNotNull(panel.open)
    }

    @Test fun edgeTapWhileTypingOnlyClosesThePanel() {
        val panel = openPanel()
        assertTrue(panel.fingerTapped(atEdge = true, typing = true))
        assertNull(panel.open)
    }

    @Test fun edgeTapWhileTypingWithNoPanelIsLeftToTheSheet() =
        assertFalse(ToolPanelState().fingerTapped(atEdge = true, typing = true))

    @Test fun linkTapClosesThePanelAndStillOpensTheLink() {
        val panel = openPanel()
        assertFalse(panel.fingerTapped(atEdge = false, typing = false, onLink = true))
        assertNull(panel.open)
    }

    @Test fun linkTapAtTheEdgeClosesThePanelAndStillOpensTheLink() {
        val panel = openPanel()
        assertFalse(panel.fingerTapped(atEdge = true, typing = false, onLink = true))
        assertNull(panel.open)
    }

    @Test fun linkTapWhileTypingOnlyClosesThePanel() {
        val panel = openPanel()
        assertTrue(panel.fingerTapped(atEdge = false, typing = true, onLink = true))
        assertNull(panel.open)
    }

    @Test fun linkTapWithNoPanelIsLeftToTheSheet() = assertFalse(ToolPanelState().fingerTapped(onLink = true))

    @Test fun fingerNavigatingClosesThePanel() {
        val panel = openPanel()
        panel.fingerNavigated()
        assertNull(panel.open)
    }

    @Test fun penPressOutsideCloses() {
        val panel = openPanel()
        panel.pressed(listOf(change(1, PointerType.Stylus, outside, down = true)))
        assertNull(panel.open)
    }

    @Test fun eraserEndPressOutsideCloses() {
        val panel = openPanel()
        panel.pressed(listOf(change(1, PointerType.Eraser, outside, down = true)))
        assertNull(panel.open)
    }

    @Test fun penPressInsideLeavesItOpen() {
        val panel = openPanel()
        panel.pressed(listOf(change(1, PointerType.Stylus, inside, down = true)))
        assertEquals(Panel.AddColour, panel.open)
    }

    @Test fun fingerPressOutsideLeavesItOpen() {
        val panel = openPanel()
        panel.pressed(listOf(change(1, PointerType.Touch, outside, down = true)))
        assertEquals(Panel.AddColour, panel.open)
    }

    @Test fun penPressWhileAPalmRestsStillCloses() {
        val panel = openPanel()
        val palm = change(1, PointerType.Touch, outside, down = false)
        panel.pressed(listOf(palm, change(2, PointerType.Stylus, outside, down = true)))
        assertNull(panel.open)
    }

    @Test fun palmLandingWhileThePenRestsDoesNotClose() {
        val panel = openPanel()
        val pen = change(1, PointerType.Stylus, inside, down = false)
        panel.pressed(listOf(pen, change(2, PointerType.Touch, outside, down = true)))
        assertEquals(Panel.AddColour, panel.open)
    }

    @Test fun penPressOnTheButtonThatOpenedItDoesNotReopenIt() {
        val panel = openPanel()
        panel.pressed(listOf(change(1, PointerType.Stylus, outside, down = true)))
        panel.toggle(Panel.AddColour) // the button's click, after the press closed it
        assertNull(panel.open)
        panel.toggle(Panel.AddColour) // a later tap opens it again
        assertEquals(Panel.AddColour, panel.open)
    }

    @Test fun aLaterFingerTapOnTheButtonOpensItAfterAPenStrokeClosedIt() {
        val panel = openPanel()
        panel.pressed(listOf(change(1, PointerType.Stylus, outside, down = true))) // a stroke on the Page
        panel.pressed(listOf(change(2, PointerType.Touch, inside, down = true))) // finger on the button
        panel.toggle(Panel.AddColour)
        assertEquals(Panel.AddColour, panel.open)
    }

    @Test
    fun textSizeTogglesLikeOtherPanels() {
        val panel = ToolPanelState()
        panel.toggle(Panel.TextSize)
        assertEquals(Panel.TextSize, panel.open)
        panel.toggle(Panel.TextSize)
        assertNull(panel.open)
    }

    @Test
    fun panelCentresOnTheAnchor() {
        val home = PanelHome(left = 1000f, width = 200f, rootWidth = 2800f)
        assertEquals(400f, home.shiftTo(1500f))
        assertEquals(0f, home.shiftTo(1100f))
    }

    @Test
    fun panelShiftStaysOnScreen() {
        val home = PanelHome(left = 1000f, width = 200f, rootWidth = 1600f)
        assertEquals(-1000f, home.shiftTo(20f))
        assertEquals(400f, home.shiftTo(1590f))
    }

    @Test
    fun panelWiderThanScreenSitsAtTheLeftEdge() {
        val home = PanelHome(left = 100f, width = 2000f, rootWidth = 1600f)
        assertEquals(-100f, home.shiftTo(800f))
    }
}
