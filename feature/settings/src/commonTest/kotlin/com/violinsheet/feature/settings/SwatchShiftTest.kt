package com.violinsheet.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class SwatchShiftTest {
    private fun shifts(dragged: Int, target: Int) = (0 until 5).map { swatchShift(it, dragged, target) }

    @Test
    fun draggingForwardShiftsPassedSwatchesBack() = assertEquals(listOf(0, 0, -1, -1, 0), shifts(1, 3))

    @Test
    fun draggingBackShiftsPassedSwatchesForward() = assertEquals(listOf(0, 1, 1, 0, 0), shifts(3, 1))

    @Test
    fun targetEqualToOriginShiftsNothing() = assertEquals(listOf(0, 0, 0, 0, 0), shifts(2, 2))
}
