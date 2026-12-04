package com.violinsheet.feature.annotation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.violinsheet.core.ink.FRAME_MIN_SIDE
import com.violinsheet.core.ink.PagePlacement
import com.violinsheet.core.ink.Selection
import com.violinsheet.core.ink.SelectionFrame
import com.violinsheet.core.ink.drawSelectionFrame
import com.violinsheet.feature.annotation.edit.EDIT_FRAME_GAP

internal class GroupFrame(val page: PagePlacement, val frame: SelectionFrame, val gap: Dp)

internal fun MisfitEditing.groupFrame(misfit: Misfit, placements: List<PagePlacement>): GroupFrame? {
    val (pageIndex, frame) = unionFrame() ?: return null
    val page = placements.firstOrNull { it.pageIndex == pageIndex } ?: return null
    return GroupFrame(page, frame, misfit.frameGap)
}

internal val Misfit.frameGap: Dp get() = if (this == Misfit.Ink) 0.dp else EDIT_FRAME_GAP

internal fun GroupFrame.asInkSelection(selection: Selection, density: Density): Selection = with(density) {
    val shown = frame.shownAt(page, FRAME_MIN_SIDE.toPx(), gap.toPx())
    // The Ink layer applies the move preview to its frame again, so take it off here.
    val moved = selection.preview?.let { it.apply(selection.frame.center) - selection.frame.center } ?: Offset.Zero
    selection.copy(frame = shown.copy(center = shown.center - moved))
}

internal fun DrawScope.drawGroupFrame(group: GroupFrame, colour: Color, path: Path) =
    drawSelectionFrame(group.frame, null, group.page, colour, path, rotatable = false, handles = false, gap = group.gap)
