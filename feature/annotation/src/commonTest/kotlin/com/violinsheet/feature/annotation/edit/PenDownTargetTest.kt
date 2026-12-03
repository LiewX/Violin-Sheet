package com.violinsheet.feature.annotation.edit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import com.violinsheet.core.ink.FrameHit
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.SelectionFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PenDownTargetTest {
    private val left = PagePlacement(0, Size(600f, 800f), scale = 1f, offset = Offset.Zero)
    private val right = PagePlacement(1, Size(600f, 800f), scale = 1f, offset = Offset(600f, 0f))
    private val spread = listOf(left, right)

    private val frame = SelectionFrame(Offset(590f, 110f), Size(10f, 10f), 0f)
    private val cover = EditSelection(0, emptySet(), frame, null, resizable = true, coverIds = setOf(7L))
    private val symbol = EditSelection(0, setOf(5L), frame, null)

    private fun target(tool: EditTool, selection: EditSelection?, at: Offset) =
        penDownTarget(tool, selection, spread, at, Density(1f), minSidePx = 24f, gapPx = 6f)

    private val topRight = frame.shownAt(left, 24f, 6f).corners()[1]

    @Test fun theShownCornerReachesOverTheNextPage() {
        assertTrue(topRight.x > 600f, "corner at $topRight")
    }

    @Test fun aCoverCornerOverTheNextPageGoesToTheCoversPage() {
        for (tool in listOf(EditTool.Cover, EditTool.Lasso)) {
            assertEquals(left to FrameHit.Corner(1), target(tool, cover, topRight), "$tool")
        }
    }

    @Test fun aSymbolHandleOverTheNextPageGoesToTheSymbolsPage() {
        for (tool in listOf(EditTool.Symbol, EditTool.Lasso)) {
            assertEquals(left to FrameHit.Corner(1), target(tool, symbol, topRight), "$tool")
        }
    }

    @Test fun theFrameOverTheNextPageMovesIt() {
        assertEquals(left to FrameHit.Inside, target(EditTool.Cover, cover, Offset(605f, 110f)))
    }

    @Test fun offTheFrameTheNextPageTakesThePen() {
        assertEquals(right to FrameHit.Outside, target(EditTool.Cover, cover, Offset(660f, 110f)))
        assertEquals(right to FrameHit.Outside, target(EditTool.Symbol, symbol, Offset(660f, 300f)))
    }

    @Test fun withNoSelectionThePageUnderThePenTakesIt() {
        assertEquals(right to FrameHit.Outside, target(EditTool.Cover, null, topRight))
        assertEquals(left to FrameHit.Outside, target(EditTool.Lasso, null, Offset(300f, 300f)))
    }

    @Test fun aSelectionOnAPageNotShownIsSkipped() {
        val gone = cover.copy(pageIndex = 4)
        assertEquals(right to FrameHit.Outside, target(EditTool.Cover, gone, topRight))
    }

    @Test fun offEveryPageNothingTakesThePen() {
        assertNull(target(EditTool.Cover, cover, Offset(1300f, 110f)))
    }
}
