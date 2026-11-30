package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A hairpin's geometry (#17): the opening formula, the tip by kind whatever the stored order, bounds and hits. */
class HairpinShapeTest {
    private fun near(expected: Float, actual: Float, what: String = "") =
        assertTrue(abs(expected - actual) < 1e-3f, "$what expected $expected, got $actual")

    private fun near(expected: Offset, actual: Offset, what: String = "") {
        near(expected.x, actual.x, "$what x")
        near(expected.y, actual.y, "$what y")
    }

    private fun near(expected: Rect, actual: Rect) {
        near(expected.left, actual.left, "left")
        near(expected.top, actual.top, "top")
        near(expected.right, actual.right, "right")
        near(expected.bottom, actual.bottom, "bottom")
    }

    private fun crescendo(from: Float = 100f, to: Float = 130f) = HairpinShape(Offset(from, 100f), Offset(to, 100f), true, 5f)

    @Test fun theOpeningFollowsTheFormulaInStaffSpaces() {
        near(2.649f, hairpinOpening(10f, 5f), "L = 2 sp")
        near(4.653f, hairpinOpening(30f, 5f), "L = 6 sp")
        near(1.489f, hairpinOpening(5f, 5f), "L = 1 sp")
        near(6.899f, hairpinOpening(30f, 10f), "200 %: L = 3 sp at space 10")
        assertTrue(hairpinOpening(5000f, 5f) < 6.25f, "never 1.25 sp")
        assertEquals(0f, hairpinOpening(30f, 0f))
    }

    @Test fun aCrescendoStoredRightToLeftStillOpensRight() {
        val shape = HairpinShape(Offset(130f, 100f), Offset(100f, 100f), true, 5f)
        near(Offset(100f, 100f), shape.tip, "tip")
        near(Offset(130f, 97.6735f), shape.openTop, "openTop")
        near(Offset(130f, 102.3265f), shape.openBottom, "openBottom")
        assertEquals(listOf(shape.openTop, shape.tip, shape.openBottom), shape.lines)
    }

    @Test fun aDecrescendoHasItsTipOnTheRight() {
        val shape = HairpinShape(Offset(100f, 100f), Offset(130f, 100f), false, 5f)
        near(Offset(130f, 100f), shape.tip, "tip")
        near(100f, shape.openTop.x, "opens left")
    }

    @Test fun theBoundsHoldTheLinesWithTheirRoundCaps() {
        near(Rect(99.6f, 97.2735f, 130.4f, 102.7265f), crescendo().bounds)
        near(Rect(99.6f, 98.2755f, 110.4f, 101.7245f), crescendo(to = 110f).bounds)
    }

    @Test fun theEraserTouchesTheLinesOnly() {
        val shape = crescendo()
        assertFalse(shape.touches(Offset(125f, 100f), 0.5f), "inside the wedge, 1.933 from the lines")
        assertTrue(shape.touches(Offset(125f, 98.06f), 0.5f), "on the upper line")
        assertTrue(shape.touches(Offset(100f, 100f), 0.5f), "the tip")
    }

    @Test fun insideTheWedge() {
        val shape = crescendo()
        assertTrue(shape.insideWedge(Offset(125f, 100f)))
        assertTrue(shape.insideWedge(Offset(105f, 100.3f)), "half-width 0.388 there")
        assertFalse(shape.insideWedge(Offset(105f, 101f)))
        assertFalse(shape.insideWedge(Offset(131f, 100f)), "past the open end")
        assertFalse(shape.insideWedge(Offset(99f, 100f)), "before the tip")
    }

    @Test fun anEndUnderOneStaffSpaceIsPushedToIt() {
        assertEquals(105f, hairpinEnd(100f, 103f, 2f, 5f))
        assertEquals(95f, hairpinEnd(100f, 97f, 2f, 5f))
        assertEquals(101.5f, hairpinEnd(100f, 101.5f, 2f, 5f), "within the reach: a tap")
        assertEquals(90f, hairpinEnd(100f, 90f, 2f, 5f))
    }
}
