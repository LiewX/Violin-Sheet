package com.violinsheet.core.pdf

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntRect
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaperSampleTest {
    private val cream = 0xFFF3EBD8.toInt()
    private val a4 = Size(595f, 842f)

    private val box = sampleBox(a4, Rect(100f, 200f, 140f, 210f))!!
    private fun page(paper: Int) = IntArray(box.area.width * box.area.height) { paper }
    private fun IntArray.fill(left: Int, top: Int, right: Int, bottom: Int, argb: Int) {
        for (y in top until bottom) for (x in left until right) this[y * box.area.width + x] = argb
    }
    private fun colourOf(pixels: IntArray) = paperColour(pixels, box.area.width, box.area.height, box.inner)

    @Test fun theBoxIsTheBandAt4PxPerPt() {
        assertEquals(IntRect(384, 784, 576, 856), box.area)
        assertEquals(IntRect(12, 12, 180, 60), box.inner)
        assertEquals(2380, box.pageWidth)
    }

    @Test fun whiteBandGivesWhite() = assertEquals(WHITE, colourOf(page(WHITE)))

    @Test fun creamBandWithAStaffLineAndASlurEndCrossingItGivesCream() {
        val pixels = page(cream)
        pixels.fill(0, 30, box.area.width, 34, INK)
        pixels.fill(170, 0, 192, 20, INK)
        pixels.fill(12, 12, 180, 60, INK)
        assertEquals(cream, colourOf(pixels))
    }

    @Test fun theBandIsClippedAtThePagesTopLeftCorner() {
        val corner = sampleBox(a4, Rect(0f, 0f, 20f, 10f))!!
        assertEquals(IntRect(0, 0, 96, 56), corner.area)
        assertEquals(IntRect(-4, -4, 84, 44), corner.inner)
        val pixels = IntArray(96 * 56) { INK }
        for (y in 0 until 56) for (x in 0 until 96) if (x >= 84 || y >= 44) pixels[y * 96 + x] = cream
        assertEquals(cream, paperColour(pixels, 96, 56, corner.inner))
    }

    @Test fun greyNoiseGivesItsMean() {
        val random = Random(18)
        val pixels = page(WHITE)
        for (i in pixels.indices) {
            val v = 200 + random.nextInt(-6, 7)
            pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val band = pixels.filterIndexed { i, _ ->
            val x = i % box.area.width
            val y = i / box.area.width
            x !in 12 until 180 || y !in 12 until 60
        }
        val mean = band.sumOf { it and 0xFF } / band.size.toDouble()
        val grey = colourOf(pixels)
        assertTrue(abs((grey and 0xFF) - mean) <= 0.5, "got ${grey and 0xFF}, mean $mean")
        assertEquals(grey and 0xFF, (grey shr 8) and 0xFF)
        assertEquals(grey and 0xFF, (grey shr 16) and 0xFF)
    }

    @Test fun emptyBandGivesWhite() =
        assertEquals(WHITE, paperColour(IntArray(20 * 10) { INK }, 20, 10, IntRect(-4, -4, 30, 20)))

    @Test fun aTieGoesToTheBrighterColour() {
        val pixels = IntArray(4) { INK }
        pixels[2] = cream
        pixels[3] = cream
        assertEquals(cream, paperColour(pixels, 4, 1, IntRect(0, 0, 0, 0)))
    }

    @Test fun aBandOffThePageHasNoBox() {
        assertNull(sampleBox(a4, Rect(700f, 900f, 720f, 910f)))
        assertNull(sampleBox(Size(0f, 842f), Rect(10f, 10f, 20f, 20f)))
    }

    private class FailingPdf : PdfDocument {
        var renders = 0
        override val pageCount = 1
        override suspend fun pageSizes() = listOf(Size(595f, 842f))
        override suspend fun render(index: Int, width: Int, height: Int, area: IntRect): ImageBitmap {
            renders++
            throw IllegalStateException("damaged page")
        }
        override fun close() = Unit
    }

    @Test fun aFailedRenderThrowsSoTheCallerCanKeepACoversColour() = runTest {
        val pdf = FailingPdf()
        assertFailsWith<IllegalStateException> { pdf.samplePaper(0, a4, Rect(100f, 200f, 140f, 210f)) }
        assertEquals(1, pdf.renders)
    }

    @Test fun aBandOffThePageIsWhiteWithoutRendering() = runTest {
        val pdf = FailingPdf()
        assertEquals(WHITE, pdf.samplePaper(0, a4, Rect(700f, 900f, 720f, 910f)))
        assertEquals(0, pdf.renders)
    }

    @Test fun aPageSizedCoverRendersBelow4PxPerPt() {
        val whole = sampleBox(a4, Rect(0f, 0f, 595f, 842f))!!
        assertTrue(whole.area.width.toLong() * whole.area.height <= 4_000_000L + whole.area.width + whole.area.height)
        assertTrue(whole.pageWidth < 595 * 4)
    }
}
