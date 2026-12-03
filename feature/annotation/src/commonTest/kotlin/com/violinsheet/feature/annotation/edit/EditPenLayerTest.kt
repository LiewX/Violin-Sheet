package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.beyondSlop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EditPenLayerTest {
    // Page shown at 2 px per point, offset by (10, 20).
    private val placement = PagePlacement(0, Size(600f, 800f), scale = 2f, offset = Offset(10f, 20f))

    @Test fun aPenWithinTheSlopTapped() {
        assertFalse(beyondSlop(Offset(100f, 100f), Offset(105f, 106f), slopPx = 8f))
        assertFalse(beyondSlop(Offset(100f, 100f), Offset(108f, 100f), slopPx = 8f))
        assertTrue(beyondSlop(Offset(100f, 100f), Offset(106f, 106f), slopPx = 8f))
    }

    @Test fun theSideButtonHeldAtPenDownErasesWithEveryTool() {
        for (tool in EditTool.entries) {
            assertEquals(EditTool.Eraser, editToolForGesture(tool, eraseHeld = true), "$tool, button held")
            assertEquals(tool, editToolForGesture(tool, eraseHeld = false), "$tool, no button")
        }
    }

    @Test fun aScreenReachIsPagePointsAtTheZoom() {
        assertEquals(4f, placement.pagePoints(8f))
        assertEquals(8f, placement.copy(scale = 0.5f).pagePoints(4f))
    }

    // A fingering-sized frame, 4 × 5 pt around (100, 100): 8 × 10 px, shown 24 px a side; screen centre (210, 220).
    private val small = SelectionFrame(Offset(100f, 100f), Size(2f, 2.5f), 0f)

    private fun hit(x: Float, y: Float, frame: SelectionFrame = small) =
        symbolFrameHit(frame, placement, Offset(x, y), handleRadiusPx = 24f, insideMarginPx = 8f, minSidePx = 24f)

    @Test fun aSmallFramesMiddleMovesRatherThanResizes() {
        // Every corner's hit circle covers the centre; the centre is nearer, so it is a move.
        assertEquals(FrameHit.Inside, hit(210f, 220f))
        assertEquals(FrameHit.Inside, hit(214f, 223f))
    }

    @Test fun aSmallFramesCornerStillResizes() {
        // Shown corners at (198, 208) … (222, 232).
        assertEquals(FrameHit.Corner(2), hit(222f, 232f))
        assertEquals(FrameHit.Corner(2), hit(226f, 236f))
        assertEquals(FrameHit.Corner(0), hit(197f, 206f))
    }

    @Test fun theShownFrameIsGrownByTheGapAfterTheMinimumSide() {
        // 24 px min side = 12 pt, so a half side of 6 pt; a 12 px gap = 6 pt; shown half 12 pt.
        val shown = small.shownAt(placement, 24f, 12f)
        assertEquals(Size(12f, 12f), shown.halfSize)
        val big = SelectionFrame(Offset(100f, 100f), Size(20f, 30f), 0f).shownAt(placement, 24f, 12f)
        assertEquals(Size(26f, 36f), big.halfSize)
    }

    @Test fun aPointInTheGapOutsideTheGlyphBoxIsInside() {
        val frame = SelectionFrame(Offset(100f, 100f), Size(20f, 30f), 0f)
        // Box right edge at screen x 10 + 240 = 250; the gap reaches 262, the 8 px margin 270.
        fun gapHit(x: Float, gap: Float) =
            symbolFrameHit(frame, placement, Offset(x, 220f), handleRadiusPx = 4f, insideMarginPx = 0f, minSidePx = 24f, gapPx = gap)
        assertEquals(FrameHit.Outside, gapHit(256f, 0f))
        assertEquals(FrameHit.Inside, gapHit(256f, 12f))
    }

    @Test fun theGapKeepsTheScaleOfTheSymbolsInStep() {
        val shown = small.shown(minSide = 12f, gap = 6f)
        assertEquals(1f, gapKeptScale(1f, shown, 6f))
        assertEquals(3f, gapKeptScale(2f, shown, 6f))
        assertEquals(2f, gapKeptScale(2f, shown, 0f))
    }

    // The catch areas at 1 px per dp; the small frame shown 24 px a side (no gap): corners (198, 208) … (222, 232).
    private fun caught(tool: EditTool, x: Float, y: Float, frame: SelectionFrame = small): FrameHit =
        symbolCatch(tool, frame, true, placement, Offset(x, y), Density(1f), minSidePx = 24f).asFrameHit()

    // A larger frame, screen x 170 … 250, y 160 … 280: its corners are far from the middle of its right edge.
    private val large = SelectionFrame(Offset(100f, 100f), Size(20f, 30f), 0f)

    @Test fun theSymbolToolCatchesOnlyInsideTheDrawnFrameOrOnADot() {
        assertEquals(FrameHit.Outside, caught(EditTool.Symbol, 224f, 220f), "2 px outside the frame's edge")
        assertEquals(FrameHit.Inside, caught(EditTool.Symbol, 215f, 220f))
        assertEquals(FrameHit.Corner(2), caught(EditTool.Symbol, 224f, 234f), "on the drawn dot")
        assertEquals(FrameHit.Outside, caught(EditTool.Symbol, 229f, 239f), "10 px from the corner, outside the dot")
    }

    @Test fun theLassoToolKeepsItsWiderCatch() {
        assertEquals(FrameHit.Corner(2), caught(EditTool.Lasso, 229f, 239f), "within the 24 px handle reach")
        assertEquals(FrameHit.Inside, caught(EditTool.Lasso, 256f, 220f, large), "within the 8 px inside margin")
        assertEquals(FrameHit.Outside, caught(EditTool.Symbol, 256f, 220f, large), "the Symbol tool has no margin")
    }

    @Test fun aSymbolFrameHasNoRotateHandle() {
        // Where a stroke selection's handle would be (32 px above the top edge's middle): outside.
        assertEquals(FrameHit.Outside, hit(210f, 176f))
        assertEquals(FrameHit.Outside, hit(400f, 400f))
    }
}
