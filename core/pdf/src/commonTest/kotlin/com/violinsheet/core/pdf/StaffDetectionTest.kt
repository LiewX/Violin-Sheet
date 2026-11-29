package com.violinsheet.core.pdf

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StaffDetectionTest {
    @Test
    fun portraitPagesRenderAt1600PxWide() = assertEquals(IntSize(1600, 2264), detectionSize(Size(595f, 842f)))

    @Test
    fun landscapePagesRenderAt2200PxWide() = assertEquals(IntSize(2200, 1555), detectionSize(Size(842f, 595f)))

    @Test
    fun anEmptyPageSizeHasNoRenderSize() {
        assertNull(detectionSize(Size(0f, 842f)))
        assertNull(detectionSize(Size(595f, 0f)))
    }

    @Test
    fun aSpaceInPixelsConvertsToPagePoints() = assertEquals(5f, pixelsToPoints(13.445f, renderWidth = 1600, pageWidth = 595f), 0.01f)
}
