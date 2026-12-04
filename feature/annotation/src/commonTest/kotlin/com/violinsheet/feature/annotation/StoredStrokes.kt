package com.violinsheet.feature.annotation

import com.violinsheet.core.data.ink.InkStrokeRow
import com.violinsheet.core.ink.InkStroke
import com.violinsheet.core.ink.encodeInkPoints

internal fun storedRow(sheetId: Long, stroke: InkStroke) =
    InkStrokeRow(stroke.id, sheetId, stroke.pageIndex, stroke.colour, stroke.size, encodeInkPoints(stroke.points), stroke.tool.stored)
