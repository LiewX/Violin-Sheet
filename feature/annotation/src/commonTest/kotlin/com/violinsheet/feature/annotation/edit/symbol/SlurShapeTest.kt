package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import com.violinsheet.core.data.symbol.Symbol
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SlurShapeTest {
    private fun near(expected: Float, actual: Float, what: String = "") =
        assertTrue(abs(expected - actual) < 1e-3f, "$what expected $expected, got $actual")

    private fun near(expected: Offset, actual: Offset) {
        near(expected.x, actual.x, "x")
        near(expected.y, actual.y, "y")
    }

    // A 40 pt chord at 5 pt per staff space is 8 spaces long: its printed arch is 1.2782 sp = 6.3909 pt high.
    private val h = 6.3909f

    @Test fun theArchHeightFollowsPrintedMusicSpacing() {
        // h = 2·(2/π)·atan(π·0.25·L/4) staff spaces, worked out by hand for L = 2, 8 and 40 spaces.
        near(0.4764f * 5f, archHeight(10f, 5f), "a short tie, L = 2")
        near(h, archHeight(40f, 5f), "L = 8")
        near(1.8388f * 5f, archHeight(200f, 5f), "a long slur, L = 40")
        near(0f, archHeight(0f, 5f), "zero length")
        near(0f, archHeight(40f, 0f), "no space")
    }

    @Test fun theSliderDoublingTheSpaceDoublesTheHeightAtTheSameLengthInSpaces() {
        near(2 * h, archHeight(80f, 10f), "8 spaces at 10 pt")
        // The same 40 pt chord is 4 spaces at 10 pt: higher, but less than double.
        near(8.4769f, archHeight(40f, 10f), "the same chord")
    }

    @Test fun theStoredBendIsReadByItsSignOnly() {
        assertEquals(1f, directionOf(1f))
        assertEquals(-1f, directionOf(-1f))
        assertEquals(-1f, directionOf(-12f), "an old magnitude below")
        assertEquals(1f, directionOf(6f), "an old magnitude above")
        assertEquals(1f, directionOf(0f))
        assertEquals(1f, directionOf(null))
    }

    @Test fun aboveArchesUpThePageBelowDown() {
        // y grows down the Page: above is smaller y.
        near(Offset(60f, 50f - h), SlurShape(Offset(40f, 50f), Offset(80f, 50f), 1f, 5f).apex)
        near(Offset(60f, 50f + h), SlurShape(Offset(40f, 50f), Offset(80f, 50f), -1f, 5f).apex)
    }

    @Test fun aboveStaysAboveForARightToLeftChord() {
        near(Offset(60f, 50f - h), SlurShape(Offset(80f, 50f), Offset(40f, 50f), 1f, 5f).apex)
    }

    @Test fun onAVerticalChordAboveIsToTheLeft() {
        near(Offset(50f - h, 60f), SlurShape(Offset(50f, 40f), Offset(50f, 80f), 1f, 5f).apex)
        near(Offset(50f - h, 60f), SlurShape(Offset(50f, 80f), Offset(50f, 40f), 1f, 5f).apex)
    }

    @Test fun theCurveRunsFromStartThroughTheApexToEnd() {
        val shape = SlurShape(Offset(40f, 50f), Offset(80f, 50f), 1f, 5f)
        val samples = shape.samples()
        near(Offset(40f, 50f), samples.first())
        near(Offset(80f, 50f), samples.last())
        near(shape.apex, samples[samples.size / 2])
        assertTrue(samples.all { it.y in (50f - h - 1e-3f)..50f })
    }

    @Test fun theDirectionDotSitsOutsideTheArchAwayFromTheNotes() {
        val above = SlurShape(Offset(40f, 50f), Offset(80f, 50f), 1f, 5f)
        // Half the 1.1 pt middle thickness, plus what the pen layer adds on screen.
        near(Offset(60f, 50f - h - 0.55f - 2f), above.dot(SlurHandle.Direction, 2f))
        val below = SlurShape(Offset(40f, 50f), Offset(80f, 50f), -1f, 5f)
        near(Offset(60f, 50f + h + 0.55f), below.dot(SlurHandle.Direction))
        assertEquals(above.start, above.dot(SlurHandle.Start))
        assertEquals(above.end, above.dot(SlurHandle.End, 2f))
    }

    @Test fun thicknessFollowsTheStaffSpaceAndTheSymbolScale() {
        near(1.1f, SlurShape(Offset.Zero, Offset(40f, 0f), 1f, 5f).midThickness)
        near(0.5f, SlurShape(Offset.Zero, Offset(40f, 0f), 1f, 5f).endThickness)
        near(2.2f, SlurShape(Offset.Zero, Offset(40f, 0f), 1f, 10f).midThickness)
    }

    @Test fun theBoundsHoldTheCurveWithHalfItsThickness() {
        val b = SlurShape(Offset(40f, 50f), Offset(80f, 50f), 1f, 5f).bounds
        near(40f - 0.55f, b.left, "left")
        near(80f + 0.55f, b.right, "right")
        near(50f - h - 0.55f, b.top, "top")
        near(50f + 0.55f, b.bottom, "bottom")
    }

    @Test fun theDistanceIsZeroOnTheCurveAndGrowsOffIt() {
        val shape = SlurShape(Offset(40f, 50f), Offset(80f, 50f), 1f, 5f)
        near(0f, shape.distanceTo(shape.start), "start")
        near(0f, shape.distanceTo(shape.end), "end")
        assertTrue(shape.distanceTo(shape.apex) < 0.05f, "apex")
        near(3f, shape.distanceTo(Offset(40f, 53f)), "below the start")
        // The chord's midpoint is the arch height away from the apex, about as far from the rest of the curve.
        assertTrue(shape.distanceTo(Offset(60f, 50f)) > 5f, "under the arch")
    }

    @Test fun theInnerEdgeIsFlatterByTheMidThicknessLessTheTips() {
        near(h - (1.1f - 0.5f), SlurShape(Offset(40f, 50f), Offset(80f, 50f), 1f, 5f).innerBend)
        near(-h + 0.6f, SlurShape(Offset(40f, 50f), Offset(80f, 50f), -1f, 5f).innerBend)
        // An arch flatter than that inset (a 1 pt tie: 0.25 pt high) collapses to the chord, never past it.
        near(0f, SlurShape(Offset(40f, 50f), Offset(41f, 50f), 1f, 5f).innerBend)
    }

    @Test fun aSlurSymbolReadsItsEndpointsDirectionAndScale() {
        val s = Symbol(1, 0, "slur", 40f, 50f, 2f, 0, endX = 80f, endY = 50f, bend = -4f)
        val shape = SlurShape.of(s, 5f)
        assertEquals(Offset(40f, 50f), shape.start)
        assertEquals(Offset(80f, 50f), shape.end)
        assertEquals(-1f, shape.direction)
        near(2.2f, shape.midThickness)
        // The scale counts in the space: 40 pt at 10 pt per space.
        near(-8.4769f, shape.bend)
    }
}
