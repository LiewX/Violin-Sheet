package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.text.TextBox
import com.violinsheet.core.ink.PagePlacement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextHitTestTest {
    private val pageSize = Size(600f, 800f)
    private val left = PagePlacement(0, pageSize, 1f, Offset.Zero)
    private val right = PagePlacement(1, pageSize, 1f, Offset(600f, 0f))
    private val reach = TextReach(tap = 8f, gap = 6f, handleInside = 6f, handleOutside = 24f, doubleTap = 24f)

    private fun box(id: Long, page: Int = 0) = TextBox(id, page, 0f, 0f, null, "p", true, 10f, 0)

    private fun press(
        at: Offset,
        boxes: List<TextBox>,
        rects: Map<Long, Rect>,
        selection: Long? = null,
        typing: Boolean = false,
        placements: List<PagePlacement> = listOf(left, right),
    ) = textPressAt(at, placements, boxes, selection, typing, reach) { b, _ -> rects.getValue(b.id) }

    private fun linked(id: Long, page: Int = 0, link: String? = "https://a.org") = box(id, page).copy(link = link)

    private fun linkHit(
        at: Offset,
        boxes: List<TextBox>,
        rects: Map<Long, Rect>,
        typingId: Long? = null,
    ) = linkAt(at, listOf(left, right), boxes, typingId, reach) { b, _ -> rects.getValue(b.id) }

    @Test fun linkAtFindsALinkedBoxWithinTheTapReach() {
        val rects = mapOf(1L to Rect(100f, 100f, 200f, 120f))
        assertEquals(1L, linkHit(Offset(150f, 110f), listOf(linked(1)), rects)?.id)
        assertEquals(1L, linkHit(Offset(205f, 110f), listOf(linked(1)), rects)?.id)
        assertNull(linkHit(Offset(212f, 110f), listOf(linked(1)), rects))
    }

    @Test fun linkAtSkipsTheTypedBoxAndBoxesWithoutALink() {
        val rects = mapOf(1L to Rect(100f, 100f, 200f, 120f), 2L to Rect(100f, 100f, 200f, 120f))
        assertNull(linkHit(Offset(150f, 110f), listOf(linked(1)), rects, typingId = 1L))
        assertNull(linkHit(Offset(150f, 110f), listOf(linked(2, link = null)), rects))
        assertEquals(1L, linkHit(Offset(150f, 110f), listOf(linked(1), linked(2, link = null)), rects)?.id)
    }

    @Test fun linkAtTakesTheTopmostLink() {
        val rects = mapOf(1L to Rect(100f, 100f, 200f, 120f), 2L to Rect(100f, 100f, 200f, 120f))
        assertEquals(2L, linkHit(Offset(150f, 110f), listOf(linked(1), linked(2)), rects)?.id)
    }

    @Test fun linkAtOnlyLooksOnThePageUnderThePoint() {
        val rects = mapOf(1L to Rect(100f, 100f, 200f, 120f))
        assertNull(linkHit(Offset(750f, 110f), listOf(linked(1)), rects))
        assertNull(linkHit(Offset(-50f, 110f), listOf(linked(1)), rects))
        assertEquals(1L, linkHit(Offset(750f, 110f), listOf(linked(1, page = 1)), rects)?.id)
    }

    @Test fun aShortSelectedBoxIsStillDraggedByItsMiddle() {
        val zoomed = PagePlacement(0, pageSize, 2f, Offset.Zero)
        val p = box(1)
        val rects = mapOf(1L to Rect(100f, 100f, 106f, 110f))
        val middle = press(Offset(206f, 210f), listOf(p), rects, selection = 1L, placements = listOf(zoomed))
        assertEquals(1L, middle?.id)
        assertEquals(TextGrip.Move, middle?.grip)
        assertEquals(Offset(103f, 105f), middle?.point)
        assertEquals(TextGrip.Right, press(Offset(216f, 210f), listOf(p), rects, 1L, placements = listOf(zoomed))?.grip)
        assertEquals(TextGrip.Left, press(Offset(196f, 210f), listOf(p), rects, 1L, placements = listOf(zoomed))?.grip)
    }

    @Test fun aHandleCatchesFromInsideTheEdgeToFarOutside() {
        val rects = mapOf(1L to Rect(100f, 100f, 300f, 120f))
        val boxes = listOf(box(1))
        assertEquals(TextGrip.Right, press(Offset(295f, 110f), boxes, rects, 1L)?.grip)
        assertEquals(TextGrip.Right, press(Offset(323f, 110f), boxes, rects, 1L)?.grip)
        assertNull(press(Offset(326f, 110f), boxes, rects, 1L)?.id)
        assertEquals(TextGrip.Move, press(Offset(292f, 110f), boxes, rects, 1L)?.grip)
        assertEquals(TextGrip.Left, press(Offset(80f, 110f), boxes, rects, 1L)?.grip)
    }

    @Test fun handlesAreNotHitUntilTheBoxIsSelected() {
        val rects = mapOf(1L to Rect(100f, 100f, 300f, 120f))
        val hit = press(Offset(295f, 110f), listOf(box(1)), rects)
        assertEquals(1L, hit?.id)
        assertEquals(TextGrip.Move, hit?.grip)
        assertNull(press(Offset(320f, 110f), listOf(box(1)), rects)?.id)
    }

    @Test fun handlesAreNotHitWhileTyping() {
        val rects = mapOf(1L to Rect(100f, 100f, 300f, 120f))
        val hit = press(Offset(295f, 110f), listOf(box(1)), rects, selection = 1L, typing = true)
        assertEquals(TextGrip.Move, hit?.grip)
        assertNull(press(Offset(320f, 110f), listOf(box(1)), rects, selection = 1L, typing = true)?.id)
    }

    @Test fun theSelectedBoxsHandleWinsOverTheNeighbouringPage() {
        val boxes = listOf(box(1, page = 0), box(2, page = 1))
        val rects = mapOf(1L to Rect(500f, 100f, 595f, 120f), 2L to Rect(0f, 100f, 50f, 120f))
        val hit = assertNotNull(press(Offset(610f, 110f), boxes, rects, selection = 1L))
        assertEquals(1L, hit.id)
        assertEquals(TextGrip.Right, hit.grip)
        assertEquals(0, hit.page.pageIndex)
        assertEquals(2L, press(Offset(610f, 110f), boxes, rects)?.id)
    }

    @Test fun theSelectedBoxsFrameWinsOffThePage() {
        val rects = mapOf(1L to Rect(500f, 795f, 560f, 800f))
        val hit = press(Offset(530f, 805f), listOf(box(1)), rects, selection = 1L)
        assertEquals(1L, hit?.id)
        assertEquals(TextGrip.Move, hit?.grip)
        assertNull(press(Offset(530f, 805f), listOf(box(1)), rects))
    }

    @Test fun theTopmostBoxWins() {
        val boxes = listOf(box(4), box(9), box(2))
        val rects = mapOf(4L to Rect(100f, 100f, 200f, 120f), 9L to Rect(150f, 105f, 250f, 125f), 2L to Rect(0f, 0f, 300f, 300f))
        assertEquals(9L, press(Offset(160f, 110f), boxes, rects)?.id)
    }

    @Test fun aBoxIsHitWithinTheTapReach() {
        val rects = mapOf(1L to Rect(100f, 100f, 200f, 120f))
        assertEquals(1L, press(Offset(207f, 110f), listOf(box(1)), rects)?.id)
        assertNull(press(Offset(209f, 110f), listOf(box(1)), rects)?.id)
    }

    @Test fun aBoxOnTheOtherPageIsNotHit() {
        val rects = mapOf(1L to Rect(0f, 100f, 50f, 120f))
        val hit = assertNotNull(press(Offset(20f, 110f), listOf(box(1, page = 1)), rects))
        assertNull(hit.id)
        assertEquals(0, hit.page.pageIndex)
    }

    @Test fun offEveryPageNothingIsPressed() {
        assertNull(press(Offset(1300f, 110f), listOf(box(1)), mapOf(1L to Rect(0f, 0f, 10f, 10f))))
    }

    @Test fun aSecondTapSoonAndNearIsADoubleTap() {
        val taps = TextDoubleTap(reach.doubleTap)
        assertFalse(taps.tap(1L, 1_000L, Offset(100f, 100f)))
        assertTrue(taps.tap(1L, 1_299L, Offset(120f, 100f)))
    }

    @Test fun aSecondTapTooLateIsNoDoubleTap() {
        val taps = TextDoubleTap(reach.doubleTap)
        taps.tap(1L, 1_000L, Offset(100f, 100f))
        assertFalse(taps.tap(1L, 1_301L, Offset(100f, 100f)))
    }

    @Test fun aSecondTapTooFarIsNoDoubleTap() {
        val taps = TextDoubleTap(reach.doubleTap)
        taps.tap(1L, 1_000L, Offset(100f, 100f))
        assertFalse(taps.tap(1L, 1_200L, Offset(130f, 100f)))
    }

    @Test fun aSecondTapOnAnotherBoxIsNoDoubleTap() {
        val taps = TextDoubleTap(reach.doubleTap)
        taps.tap(1L, 1_000L, Offset(100f, 100f))
        assertFalse(taps.tap(2L, 1_100L, Offset(100f, 100f)))
        assertTrue(taps.tap(2L, 1_200L, Offset(100f, 100f)))
    }

    @Test fun aThirdTapStartsAFreshPair() {
        val taps = TextDoubleTap(reach.doubleTap)
        taps.tap(1L, 1_000L, Offset(100f, 100f))
        assertTrue(taps.tap(1L, 1_100L, Offset(100f, 100f)))
        assertFalse(taps.tap(1L, 1_200L, Offset(100f, 100f)))
        taps.forget()
        assertFalse(taps.tap(1L, 1_250L, Offset(100f, 100f)))
    }
}
