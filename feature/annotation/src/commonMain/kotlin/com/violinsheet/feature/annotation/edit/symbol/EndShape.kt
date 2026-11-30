package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * A selected Symbol with two ends, a slur or a hairpin (#17): what the catch, the handle dots and the reshape drag ask of
 * it, Page points. Implemented by [SlurShape] and [HairpinShape].
 */
internal sealed interface EndShape {
    val start: Offset
    val end: Offset

    /** What its frame and move limit surround. */
    val bounds: Rect

    /** Its handle dots, in drawing order: a slur's ends and direction dot, a hairpin's ends only. */
    val handles: List<SlurHandle>

    /** Where [handle]'s dot is; [outside] is the drawn dot's radius and a gap (Page points), for a dot off the line. */
    fun dot(handle: SlurHandle, outside: Float = 0f): Offset

    /** Whether a pen of [reach] Page points at [point] touches the drawn line or curve. */
    fun touches(point: Offset, reach: Float): Boolean
}
