package com.violinsheet.core.pdf

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StaffLinesTest {
    private fun detect(page: StaffPage) = staffSpace(page.pixels, page.width, page.height, A4_PX_PER_PT)

    private fun assertSpace(expected: Float, page: StaffPage) {
        val found = assertNotNull(detect(page), "no staff found, expected $expected px")
        assertTrue(abs(found - expected) <= expected * 0.03f, "found $found px, expected $expected px")
    }

    @Test
    fun spaceOf13PxIsDetected() = assertSpace(13f, StaffPage().musicPage(13f))

    @Test
    fun smallPrintSpaceOf8PxIsDetected() = assertSpace(8f, StaffPage().musicPage(8f, staves = 12, thickness = 1))

    @Test
    fun largePrintSpaceOf20PxIsDetected() = assertSpace(20f, StaffPage().musicPage(20f, staves = 8, thickness = 3))

    @Test
    fun aSkewedScanIsDetected() = assertSpace(13f, StaffPage().musicPage(13f, skewDegrees = 0.7))

    @Test
    fun theMainStaffWinsOverASmallOssia() {
        val page = StaffPage().musicPage(13f, staves = 6)
        // An ossia of 9 px spaces over a third of the width, between the main staves.
        val ossiaTop = 200 + 6 * 12 * 13f
        page.staff(ossiaTop, 9f, left = 900, right = 1450)
        page.music(ossiaTop, 9f, seed = 99, left = 900, right = 1450)
        assertSpace(13f, page)
    }

    @Test
    fun greyPaperIsDetected() =
        assertSpace(13f, StaffPage(paper = 0xFFC4C2B8.toInt(), ink = 0xFF3A3A3A.toInt()).musicPage(13f))

    @Test
    fun aSingleStaffAcrossTheWidthIsDetected() {
        val page = StaffPage()
        page.staff(1000f, 13f)
        page.music(1000f, 13f, seed = 1)
        assertSpace(13f, page)
    }

    @Test
    fun aTitlePageHasNoStaff() {
        val page = StaffPage()
        page.textLine(top = 300, letterHeight = 70, seed = 1, left = 400, right = 1200)
        page.textLine(top = 450, letterHeight = 30, seed = 2, left = 600, right = 1000)
        page.rect(130, 560, 1470, 562) // a ruled line under the title
        for (i in 0 until 30) page.textLine(top = 700 + i * 40, letterHeight = 20, seed = 10 + i)
        assertNull(detect(page))
    }

    @Test
    fun aBlankPageHasNoStaff() = assertNull(detect(StaffPage()))

    @Test
    fun aNoisyScanWithoutMusicHasNoStaff() {
        val page = StaffPage(paper = 0xFFD8D8D0.toInt())
        page.noise(0.08, seed = 3)
        assertNull(detect(page))
    }

    @Test
    fun aTableOfRuledLinesInOneStripHasNoStaff() {
        val page = StaffPage()
        // Strips are 90 px wide from x = 80; this table sits inside the 8th one.
        for (row in 0 until 40) page.rect(720, 400 + row * 13, 790, 402 + row * 13)
        assertNull(detect(page))
    }

    @Test
    fun emptyPixelsHaveNoStaff() = assertNull(staffSpace(IntArray(0), 0, 0, A4_PX_PER_PT))

    @Test
    fun tooFewPixelsForTheSizeIsAnError() {
        assertFailsWith<IllegalArgumentException> { staffSpace(IntArray(10), 100, 100, A4_PX_PER_PT) }
    }
}
