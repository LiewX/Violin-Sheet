package com.violinsheet.core.ink

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SizeCursorTest {
    private val eraser = Eraser(EraseMode.Stroke, 8f)

    @Test
    fun penRadiusIsHalfTheSizeAtZoom() {
        val pen = DrawTool(StrokeTool.Pen, 0xFF000000.toInt(), 1.5f)
        assertEquals(1.5f, sizeCursorRadius(pen, eraser, false, 2f))
    }

    @Test
    fun highlighterUsesItsOwnSize() {
        val hl = DrawTool(StrokeTool.Highlighter, 0xFFFFFF00.toInt(), 10f)
        assertEquals(10f, sizeCursorRadius(hl, eraser, false, 2f))
    }

    @Test
    fun eraserToolUsesEraserSize() {
        assertEquals(8f, sizeCursorRadius(eraser, eraser, false, 2f))
    }

    @Test
    fun eraseHeldShowsEraserSize() {
        val pen = DrawTool(StrokeTool.Pen, 0xFF000000.toInt(), 1.5f)
        assertEquals(4f, sizeCursorRadius(pen, eraser, true, 1f))
        assertEquals(4f, sizeCursorRadius(Lasso, eraser, true, 1f))
    }

    @Test
    fun lassoHasNoCircle() {
        assertNull(sizeCursorRadius(Lasso, eraser, false, 1f))
    }
}
