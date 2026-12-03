package com.violinsheet.android

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.violinsheet.core.pdf.openPdf
import com.violinsheet.core.pdf.samplePaper
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaperSampleDeviceTest {
    private val cream = Color.rgb(0xF3, 0xEB, 0xD8)
    private val width = 595
    private val height = 842

    private fun writeTintedPdf(file: File) {
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, 1).create())
            page.canvas.drawColor(cream)
            val ink = Paint().apply { color = Color.BLACK }
            for (line in 0..4) page.canvas.drawRect(50f, 200f + 6f * line, 545f, 200.6f + 6f * line, ink)
            page.canvas.drawRect(110f, 203f, 130f, 209f, ink)
            pdf.finishPage(page)
            file.outputStream().use(pdf::writeTo)
        } finally {
            pdf.close()
        }
    }

    @Test
    fun aTintedPageGivesItsPaperColour() {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("paper-sample", ".pdf", cacheDir)
        try {
            writeTintedPdf(file)
            val document = openPdf(file)
            val sampled = try {
                runBlocking {
                    document.samplePaper(0, Size(width.toFloat(), height.toFloat()), Rect(108f, 201f, 132f, 211f))
                }
            } finally {
                document.close()
            }
            val near = listOf(Color::red, Color::green, Color::blue).all { abs(it(sampled) - it(cream)) <= 8 }
            assertTrue("sampled ${Integer.toHexString(sampled)}, paper ${Integer.toHexString(cream)}", near)
        } finally {
            file.delete()
        }
    }
}
