package com.violinsheet.feature.annotation.edit.cover

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.violinsheet.core.data.symbol.Cover
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.feature.annotation.edit.EditSelection

private const val DRAFT_FILL_ALPHA = 0.3f

@Composable
internal fun CoverLayer(
    placements: List<PagePlacement>,
    covers: List<Cover>,
    draft: CoverDraft?,
    selection: EditSelection?,
    selectionColour: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        for (cover in covers) {
            val page = placements.firstOrNull { it.pageIndex == cover.pageIndex } ?: continue
            val shown = selection?.reshapedCover?.takeIf { it.id == cover.id } ?: cover
            val preview = selection?.takeIf { cover.id in it.coverIds }?.preview
            val r = screenRect(page, if (preview == null) shown.rect else shown.transformed(preview).rect)
            drawRect(Color(shown.colour), r.topLeft, r.size)
        }
        val shown = draft ?: return@Canvas
        val page = placements.firstOrNull { it.pageIndex == shown.pageIndex } ?: return@Canvas
        val r = screenRect(page, shown.rect)
        drawRect(Color.White.copy(alpha = DRAFT_FILL_ALPHA), r.topLeft, r.size)
    }
}

@Composable
internal fun CoverDraftOutline(
    placements: List<PagePlacement>,
    draft: CoverDraft?,
    selectionColour: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val outline = remember(density) {
        with(density) { Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))) }
    }
    val shown = draft ?: return
    val page = placements.firstOrNull { it.pageIndex == shown.pageIndex } ?: return
    Canvas(modifier) {
        val r = screenRect(page, shown.rect)
        drawRect(selectionColour, r.topLeft, r.size, style = outline)
    }
}

private fun screenRect(page: PagePlacement, rect: Rect) = Rect(page.toScreen(rect.topLeft), page.toScreen(rect.bottomRight))
