package com.violinsheet.feature.annotation.edit.symbol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RingedColourTest {
    private val palette = listOf(1, 2, 3)

    @Test fun allSameInPaletteIsRinged() = assertEquals(2, ringedColour(listOf(2, 2, 2), palette))

    @Test fun mixedIsNone() = assertNull(ringedColour(listOf(1, 2), palette))

    @Test fun sameButNotInPaletteIsNone() = assertNull(ringedColour(listOf(9, 9), palette))

    @Test fun emptyIsNone() = assertNull(ringedColour(emptyList(), palette))
}
