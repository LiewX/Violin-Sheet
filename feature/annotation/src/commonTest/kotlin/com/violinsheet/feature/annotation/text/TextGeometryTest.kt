package com.violinsheet.feature.annotation.text

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.text.TextBox
import kotlin.test.Test
import kotlin.test.assertEquals

class TextGeometryTest {
    private val page = Size(600f, 800f)

    private fun box(x: Float = 50f, y: Float, width: Float? = 200f) =
        TextBox(id = 1, pageIndex = 0, x = x, y = y, width = width, text = "cresc.", italic = true, size = 12f, colour = 0)

    @Test
    fun aBoxInsideItsPageIsShownWhereItIsSaved() {
        assertEquals(Rect(50f, 100f, 250f, 140f), shownRect(box(y = 100f), Size(200f, 40f), page))
    }

    @Test
    fun aBoxPastTheBottomEdgeIsPushedUp() {
        assertEquals(Rect(50f, 760f, 250f, 800f), shownRect(box(y = 780f), Size(200f, 40f), page))
    }

    @Test
    fun aBoxTallerThanItsPageIsTopAlignedAndClippedAtTheBottom() {
        assertEquals(Rect(50f, 0f, 250f, 800f), shownRect(box(y = 300f), Size(200f, 900f), page))
    }

    @Test
    fun anAutomaticWidthBoxPastTheRightEdgeIsPushedLeft() {
        assertEquals(Rect(540f, 100f, 600f, 140f), shownRect(box(x = 580f, y = 100f, width = null), Size(60f, 40f), page))
    }

    @Test
    fun aFixedWidthBoxKeepsItsX() {
        assertEquals(Rect(580f, 100f, 640f, 140f), shownRect(box(x = 580f, y = 100f, width = 60f), Size(60f, 40f), page))
    }

    @Test
    fun anAutomaticWidthBoxWiderThanItsPageStartsAtTheLeftEdge() {
        assertEquals(Rect(0f, 100f, 700f, 140f), shownRect(box(x = 300f, y = 100f, width = null), Size(700f, 40f), page))
    }
}
