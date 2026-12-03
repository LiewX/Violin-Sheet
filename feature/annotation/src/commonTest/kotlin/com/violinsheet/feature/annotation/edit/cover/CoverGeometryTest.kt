package com.violinsheet.feature.annotation.edit.cover

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Cover
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoverGeometryTest {
    private val page = Rect(0f, 0f, 200f, 300f)

    private fun cover(id: Long, left: Float, top: Float, right: Float, bottom: Float, pageIndex: Int = 0) =
        Cover(id, pageIndex, left, top, right, bottom, PAPER_WHITE)

    @Test fun aDragUpAndLeftGivesTheSameRectangleAsDownAndRight() {
        assertEquals(Rect(10f, 20f, 50f, 60f), dragRect(Offset(50f, 60f), Offset(10f, 20f), page))
        assertEquals(Rect(10f, 20f, 50f, 60f), dragRect(Offset(10f, 20f), Offset(50f, 60f), page))
    }

    @Test fun aDragPastThePageEdgeStopsAtIt() {
        assertEquals(Rect(150f, 0f, 200f, 300f), dragRect(Offset(150f, -20f), Offset(260f, 340f), page))
    }

    @Test fun aSideUnderTwoPointsGrowsAboutItsMiddle() {
        assertEquals(Rect(9.25f, 10f, 11.25f, 30f), withMinSide(Rect(10f, 10f, 10.5f, 30f), page))
        assertEquals(Rect(20f, 39.5f, 40f, 41.5f), withMinSide(Rect(20f, 40f, 40f, 41f), page))
    }

    @Test fun aGrownSideStaysInsideThePage() {
        assertEquals(Rect(0f, 0f, 2f, 2f), withMinSide(Rect(0f, 0f, 0.5f, 0.5f), page))
        assertEquals(Rect(198f, 298f, 200f, 300f), withMinSide(Rect(199.8f, 299.9f, 200f, 300f), page))
    }

    @Test fun sidesOfTwoPointsOrMoreStayAsTheyAre() {
        assertEquals(Rect(10f, 10f, 12f, 40f), withMinSide(Rect(10f, 10f, 12f, 40f), page))
    }

    @Test fun theTopmostCoverUnderThePointIsFound() {
        val covers = listOf(cover(1, 10f, 10f, 50f, 50f), cover(2, 30f, 30f, 70f, 70f), cover(3, 0f, 0f, 100f, 100f, pageIndex = 1))
        assertEquals(2L, coverAt(covers, 0, Offset(40f, 40f), 0f)?.id)
        assertEquals(1L, coverAt(covers, 0, Offset(20f, 20f), 0f)?.id)
        assertEquals(3L, coverAt(covers, 1, Offset(20f, 20f), 0f)?.id)
    }

    @Test fun aCoverCatchesWithinReachOfItsEdgeOnly() {
        val covers = listOf(cover(1, 10f, 10f, 50f, 50f))
        assertEquals(1L, coverAt(covers, 0, Offset(51.5f, 30f), 2f)?.id)
        assertNull(coverAt(covers, 0, Offset(52.5f, 30f), 2f))
        assertNull(coverAt(covers, 1, Offset(30f, 30f), 2f))
    }
}
