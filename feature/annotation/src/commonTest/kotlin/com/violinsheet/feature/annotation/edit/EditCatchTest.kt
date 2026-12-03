package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.feature.annotation.edit.symbol.EndShape
import com.violinsheet.feature.annotation.edit.symbol.HairpinShape
import com.violinsheet.feature.annotation.edit.symbol.SlurHandle
import com.violinsheet.feature.annotation.edit.symbol.SlurShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditCatchTest {
    // 1 px per Page point, no offset; the frame shown 24 px a side: corners (88, 88) … (112, 112).
    private val placement = PagePlacement(0, Size(600f, 800f), scale = 1f, offset = Offset.Zero)
    private val frame = SelectionFrame(Offset(100f, 100f), Size(4f, 4f), 0f)

    /** [handle]'s dot of this shape with its selection frame (its bounds, as the selection builds it), at density 1. */
    private fun EndShape.dotAt(handle: SlurHandle, at: PagePlacement, minSidePx: Float, gapPx: Float) =
        dotOn(handle, at, Density(1f), bounds.let { SelectionFrame(it.center, it.size / 2f, 0f) }, minSidePx, gapPx)

    private fun catchAt(tool: EditTool, x: Float, y: Float, single: Boolean = true) =
        symbolCatch(tool, frame, single, placement, Offset(x, y), Density(1f), minSidePx = 24f)

    @Test fun theSymbolToolHandlesOnTheDrawnDotMovesInsideAndMissesOutside() {
        assertEquals(Catch.Handle(2), catchAt(EditTool.Symbol, 113f, 113f), "on the drawn dot")
        assertEquals(Catch.Move, catchAt(EditTool.Symbol, 100f, 100f), "inside the frame")
        assertEquals(Catch.None, catchAt(EditTool.Symbol, 114f, 100f), "2 px outside the frame, no margin")
        assertEquals(Catch.None, catchAt(EditTool.Symbol, 130f, 130f), "10 px from the corner, outside the dot")
    }

    @Test fun theLassoToolKeepsItsWiderReach() {
        assertEquals(Catch.Handle(2), catchAt(EditTool.Lasso, 128f, 128f), "within the 24 px handle reach")
        // A large frame (right edge x 120): its corners are far from the middle of its right edge.
        val large = SelectionFrame(Offset(100f, 100f), Size(20f, 30f), 0f)
        fun large(tool: EditTool) = symbolCatch(tool, large, true, placement, Offset(126f, 100f), Density(1f), minSidePx = 24f)
        assertEquals(Catch.Move, large(EditTool.Lasso), "within the 8 px inside margin")
        assertEquals(Catch.None, large(EditTool.Symbol), "the Symbol tool has no margin")
        assertEquals(Catch.None, large(EditTool.Cover), "the Cover tool has no margin")
    }

    @Test fun theCoverToolCatchesAsStrictlyAsTheSymbolTool() {
        assertEquals(Catch.Move, catchAt(EditTool.Cover, 100f, 100f), "inside the frame")
        assertEquals(Catch.None, catchAt(EditTool.Cover, 114f, 100f), "2 px outside the frame, no margin")
        assertEquals(Catch.None, catchAt(EditTool.Cover, 128f, 128f), "outside the drawn dot")
    }

    @Test fun severalSymbolsOnlyMove() {
        assertEquals(Catch.Move, catchAt(EditTool.Symbol, 113f, 113f, single = false))
    }

    @Test fun theSymbolAndCoverToolsSkipTheSelectedOnesOnAMiss() {
        assertTrue(missSkipsSelected(EditTool.Symbol))
        assertTrue(missSkipsSelected(EditTool.Cover))
        assertFalse(missSkipsSelected(EditTool.Lasso))
    }

    // A slur (100, 100) → (140, 100) at 5 pt per staff space (8 sp long): its printed arch 6.39 pt above (apex
    // (120, 93.61)), 0.55 pt half thickness. The curve passes (109.06, 95.21).
    private val slur = SlurShape(Offset(100f, 100f), Offset(140f, 100f), 1f, 5f)

    /** At [zoom] px per Page point; [x], [y] in Page points. */
    private fun slurCatch(tool: EditTool, x: Float, y: Float, zoom: Float = 1f, shape: SlurShape = slur, single: Boolean = false) = symbolCatch(
        tool, shape.bounds.let { SelectionFrame(it.center, it.size / 2f, 0f) }, single,
        PagePlacement(0, Size(600f, 800f), zoom, Offset.Zero), Offset(x, y) * zoom, Density(1f), minSidePx = 24f, ends = shape,
    )

    @Test fun theDirectionDotSitsOutsideTheArchByItsRadiusAndAGapOnScreen() {
        // Half the thickness (0.55 pt) plus 6 + 2 dp: at 1 px per pt 8 pt off the apex, at 4× 2 pt.
        val atOne = slur.dotAt(SlurHandle.Direction, placement, 24f, 0f)
        assertEquals(120f, atOne.x, 1e-3f)
        assertEquals(93.608f - 8.55f, atOne.y, 1e-2f)
        val atFour = slur.dotAt(SlurHandle.Direction, PagePlacement(0, Size(600f, 800f), 4f, Offset.Zero), 24f, 0f)
        assertEquals(93.608f - 2.55f, atFour.y, 1e-2f)
        // Below the chord, it sits below the arch.
        val below = SlurShape(Offset(100f, 100f), Offset(140f, 100f), -1f, 5f).dotAt(SlurHandle.Direction, placement, 24f, 0f)
        assertEquals(106.392f + 8.55f, below.y, 1e-2f)
        assertEquals(slur.start, slur.dotAt(SlurHandle.Start, placement, 24f, 0f))
    }

    @Test fun theSymbolToolCatchesASelectedSlurOnItsDotsCurveAndWholeFrame() {
        assertEquals(Catch.Reshape(SlurHandle.Start), slurCatch(EditTool.Symbol, 102f, 101f))
        assertEquals(Catch.Reshape(SlurHandle.End), slurCatch(EditTool.Symbol, 140f, 100f))
        assertEquals(Catch.Reshape(SlurHandle.Direction), slurCatch(EditTool.Symbol, 120f, 86f), "the dot at (120, 85.06)")
        assertEquals(Catch.Move, slurCatch(EditTool.Symbol, 109f, 95.5f), "on the curve, 10 px from the start dot")
        assertEquals(Catch.Move, slurCatch(EditTool.Symbol, 120f, 98f), "right under the apex, off the curve: inside the frame (#34)")
        assertEquals(Catch.Move, slurCatch(EditTool.Symbol, 120f, 96.8f, zoom = 4f), "under the apex, midway to the chord")
        assertEquals(Catch.None, slurCatch(EditTool.Symbol, 120f, 70f), "outside")
    }

    @Test fun eitherToolMovesASelectedSlurFromInsideItsFrameAndNeverResizesItByACorner() {
        // Zoomed in 4×: (112, 99) is under the arch, far from every dot and off the curve. The frame is the slur's
        // bounds; its top corners are over 24 px from every dot. (94, 97) is 24 px left of the frame, past every reach.
        val bounds = slur.bounds
        for (tool in listOf(EditTool.Symbol, EditTool.Lasso)) {
            assertEquals(Catch.Move, slurCatch(tool, 112f, 99f, zoom = 4f), "$tool under the arch")
            for (single in listOf(true, false)) {
                assertEquals(Catch.Move, slurCatch(tool, bounds.left, bounds.top, zoom = 4f, single = single), "$tool top-left corner")
                assertEquals(Catch.Move, slurCatch(tool, bounds.right, bounds.top, zoom = 4f, single = single), "$tool top-right corner")
            }
            assertEquals(Catch.None, slurCatch(tool, 94f, 97f, zoom = 4f), "$tool just outside the frame")
            assertEquals(Catch.Reshape(SlurHandle.Start), slurCatch(tool, 100f, 100f, zoom = 4f), "$tool on the start dot")
            assertEquals(Catch.Reshape(SlurHandle.End), slurCatch(tool, 140f, 100f, zoom = 4f), "$tool on the end dot")
            assertEquals(Catch.Reshape(SlurHandle.Direction), slurCatch(tool, 120f, 91.06f, zoom = 4f), "$tool on the direction dot")
        }
    }

    @Test fun aSelectedSlursCurveCatchesWithinItsOwnSmallReachBeforeTheDirectionDot() {
        // Zoomed in 4× at density 1: SLUR_CURVE_REACH (3 dp) is 0.75 pt, plus the 0.55 pt half thickness.
        assertEquals(Catch.Move, slurCatch(EditTool.Symbol, 109f, 96.2f, zoom = 4f), "about 1 pt off the centre line")
        // Just above the apex, 8.6 px from the direction dot (within the Lasso's 24 px): the curve is tried first.
        assertEquals(Catch.Move, slurCatch(EditTool.Lasso, 120f, 93.2f, zoom = 4f), "on the curve, near the direction dot")
        // 1.6 pt above the centre line: beyond 3 dp + half the thickness (1.3 pt), 3.8 px from the direction dot.
        assertEquals(Catch.Reshape(SlurHandle.Direction), slurCatch(EditTool.Lasso, 120f, 92f, zoom = 4f), "past the curve's reach")
    }

    @Test fun theLassoKeepsItsCatchOnASelectedSlurPlusItsWiderDots() {
        // Zoomed in 4×, so the point is over 24 px from every dot and off the curve.
        assertEquals(Catch.Move, slurCatch(EditTool.Lasso, 112f, 99f, zoom = 4f), "inside the frame")
        assertEquals(Catch.Reshape(SlurHandle.Direction), slurCatch(EditTool.Lasso, 120f, 70f), "15 px from the direction dot")
        assertEquals(Catch.None, slurCatch(EditTool.Lasso, 170f, 120f))
    }

    // A ~20 dp tie (100, 100) → (120, 100) at 1 px per pt: the end dots catch within 20 / 4 = 5 px only.
    private val tie = SlurShape(Offset(100f, 100f), Offset(120f, 100f), 1f, 5f)

    @Test fun aShortTieMovesFromTheMiddleOfItsCurveWithEitherTool() {
        for (tool in listOf(EditTool.Symbol, EditTool.Lasso)) {
            assertEquals(Catch.Move, slurCatch(tool, 110f, tie.apex.y, shape = tie), "$tool on the middle")
            assertEquals(Catch.Move, slurCatch(tool, 106f, 97f, shape = tie), "$tool on the curve, 6.7 px from the start")
            assertEquals(Catch.Reshape(SlurHandle.Start), slurCatch(tool, 100.5f, 100f, shape = tie), "$tool on the start")
            assertEquals(Catch.Reshape(SlurHandle.End), slurCatch(tool, 121f, 101f, shape = tie), "$tool on the end")
        }
    }

    // A crescendo (100, 100) → (130, 100) at 5 pt per staff space: bounds (99.6, 97.27) … (130.4, 102.73), shown at
    // 1 px per pt as 30.8 × 24 px: x 99.6 … 130.4, y 88 … 112.
    private val hairpin = HairpinShape(Offset(100f, 100f), Offset(130f, 100f), true, 5f)

    private fun hairpinCatch(tool: EditTool, x: Float, y: Float) = symbolCatch(
        tool, hairpin.bounds.let { SelectionFrame(it.center, it.size / 2f, 0f) }, true,
        placement, Offset(x, y), Density(1f), minSidePx = 24f, ends = hairpin,
    )

    @Test fun aSelectedHairpinCatchesOnItsEndDotsElseMovesFromItsFrame() {
        assertEquals(Catch.Reshape(SlurHandle.Start), hairpinCatch(EditTool.Symbol, 100f, 100f), "the start dot, at the tip")
        assertEquals(Catch.Reshape(SlurHandle.End), hairpinCatch(EditTool.Symbol, 130f, 100f), "the end dot, open end's middle")
        assertEquals(Catch.Reshape(SlurHandle.End), hairpinCatch(EditTool.Symbol, 125.5f, 100f), "within min(6, 30 / 4) px")
        assertEquals(Catch.Move, hairpinCatch(EditTool.Symbol, 123.5f, 100f), "6.5 px from the end dot: inside the wedge")
        assertEquals(Catch.Move, hairpinCatch(EditTool.Symbol, 115f, 100f), "the middle")
        assertEquals(Catch.Reshape(SlurHandle.End), hairpinCatch(EditTool.Symbol, 125f, 102.5f), "5.6 px from the end dot")
        assertEquals(Catch.Move, hairpinCatch(EditTool.Symbol, 120f, 102.5f), "in the frame, outside the wedge")
        assertEquals(Catch.Move, hairpinCatch(EditTool.Symbol, 110f, 106f), "in the shown frame, 5 px off the lines")
        assertEquals(Catch.Reshape(SlurHandle.Start), hairpinCatch(EditTool.Symbol, 99.6f, 97.27f), "the box's corner, 2.8 px from the start dot")
        assertEquals(Catch.Move, hairpinCatch(EditTool.Symbol, 99.6f, 88f), "the shown frame's corner: never a Handle")
        assertEquals(Catch.Move, hairpinCatch(EditTool.Symbol, 130.4f, 112f), "the shown frame's corner: never a Handle")
        assertEquals(Catch.None, hairpinCatch(EditTool.Symbol, 115f, 115f), "below the shown frame")
        assertEquals(Catch.Move, hairpinCatch(EditTool.Lasso, 115f, 115f), "within the Lasso's 8 px margin")
    }

    @Test fun aSelectedHairpinHasNoDirectionDot() {
        for (tool in listOf(EditTool.Symbol, EditTool.Lasso)) {
            for (x in 80..150 step 2) for (y in 70..130 step 2) {
                assertFalse(hairpinCatch(tool, x.toFloat(), y.toFloat()) == Catch.Reshape(SlurHandle.Direction), "$tool at ($x, $y)")
            }
        }
        assertEquals(listOf(SlurHandle.Start, SlurHandle.End), hairpin.handles)
        assertEquals(Offset(100f, 100f), hairpin.dot(SlurHandle.Start))
        assertEquals(Offset(130f, 100f), hairpin.dot(SlurHandle.End, 5f), "on the centre line, whatever the gap")
    }

    // A 1-staff-space crescendo (100, 100) → (105, 100) at 5 pt per staff space, 1 px per pt: bounds x 99.6 … 105.4
    // (centre 102.5), shown with the 24 px minimum side and the 6 px gap as 36 px wide: x 84.5 … 120.5. Its dots touch
    // the shown frame's inner edges: x 84.5 + 6 = 90.5 and 120.5 − 6 = 114.5 (Q16).
    private val short = HairpinShape(Offset(100f, 100f), Offset(105f, 100f), true, 5f)

    private fun shortCatch(tool: EditTool, x: Float, y: Float) = symbolCatch(
        tool, short.bounds.let { SelectionFrame(it.center, it.size / 2f, 0f) }, true,
        placement, Offset(x, y), Density(1f), minSidePx = 24f, gapPx = 6f, ends = short,
    )

    @Test fun aShortHairpinsDotsTouchTheShownFramesInnerEdges() {
        val start = short.dotAt(SlurHandle.Start, placement, 24f, 6f)
        val end = short.dotAt(SlurHandle.End, placement, 24f, 6f)
        assertEquals(90.5f, start.x, 1e-3f)
        assertEquals(114.5f, end.x, 1e-3f)
        assertEquals(100f, start.y)
        assertEquals(100f, end.y)
        // Zoomed in 4×: 24 px is 6 pt (so 6 pt wide, not 5.8) plus a 1.5 pt gap a side, x 98 … 107; the 6 px radius is
        // 1.5 pt, so the dots are at 99.5 and 105.5, each still beyond its end.
        val zoomed = PagePlacement(0, Size(600f, 800f), 4f, Offset.Zero)
        assertEquals(99.5f, short.dotAt(SlurHandle.Start, zoomed, 24f, 6f).x, 1e-3f)
        assertEquals(105.5f, short.dotAt(SlurHandle.End, zoomed, 24f, 6f).x, 1e-3f)
    }

    @Test fun aShortHairpinsDotsCatchWithinTheirFullDrawnRadius() {
        for (tool in listOf(EditTool.Symbol, EditTool.Lasso)) {
            assertEquals(Catch.Reshape(SlurHandle.Start), shortCatch(tool, 90.5f + 5.9f, 100f), "$tool 5.9 px right of the start dot")
            assertEquals(Catch.Reshape(SlurHandle.Start), shortCatch(tool, 90.5f, 100f - 5.9f), "$tool 5.9 px above the start dot")
            assertEquals(Catch.Reshape(SlurHandle.End), shortCatch(tool, 114.5f - 5.9f, 100f), "$tool 5.9 px left of the end dot")
            assertEquals(Catch.Reshape(SlurHandle.End), shortCatch(tool, 114.5f, 105.9f), "$tool 5.9 px below the end dot")
            assertEquals(Catch.Move, shortCatch(tool, 102.5f, 100f), "$tool the middle, 12 px from each dot")
        }
        assertEquals(Catch.None, shortCatch(EditTool.Symbol, 84f, 100f), "left of the shown frame")
    }

    @Test fun aLongHairpinsDotsStayAtItsEnds() {
        // Bounds x 99.6 … 130.4, shown with the 6 px gap x 93.6 … 136.4: the dots at the ends ∓ the 0.4 pt half thickness.
        assertEquals(99.6f, hairpin.dotAt(SlurHandle.Start, placement, 24f, 6f).x, 1e-3f)
        assertEquals(130.4f, hairpin.dotAt(SlurHandle.End, placement, 24f, 6f).x, 1e-3f)
        // With no gap the frame's inner edge minus the radius is inside the hairpin: the dots are at its ends.
        assertEquals(Offset(100f, 100f), hairpin.dotAt(SlurHandle.Start, placement, 24f, 0f))
        assertEquals(Offset(130f, 100f), hairpin.dotAt(SlurHandle.End, placement, 24f, 0f))
    }

    @Test fun aSlursEndDotsIgnoreTheFrameAndKeepTheQuarterChordCap() {
        assertEquals(tie.start, tie.dotAt(SlurHandle.Start, placement, 24f, 6f))
        assertEquals(tie.end, tie.dotAt(SlurHandle.End, placement, 24f, 6f))
        val tieFrame = tie.bounds.let { SelectionFrame(it.center, it.size / 2f, 0f) }
        fun tieCatch(x: Float) = symbolCatch(EditTool.Symbol, tieFrame, false, placement, Offset(x, 100f), Density(1f), 24f, 6f, tie)
        assertEquals(Catch.Reshape(SlurHandle.End), tieCatch(115.5f), "4.5 px from the end: within 20 / 4")
        assertEquals(Catch.Move, tieCatch(114.5f), "5.5 px from the end: past the quarter-chord cap")
    }

    @Test fun aSlurDotIsTheCornerOfItsIndex() {
        assertEquals(com.violinsheet.core.ink.FrameHit.Corner(2), Catch.Reshape(SlurHandle.Direction).asFrameHit())
    }

    @Test fun aCatchIsTheFrameHitTheEditInputTakes() {
        assertEquals(com.violinsheet.core.ink.FrameHit.Corner(1), Catch.Handle(1).asFrameHit())
        assertEquals(com.violinsheet.core.ink.FrameHit.Inside, Catch.Move.asFrameHit())
        assertEquals(com.violinsheet.core.ink.FrameHit.Outside, Catch.None.asFrameHit())
    }
}
