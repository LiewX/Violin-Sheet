package com.violinsheet.feature.annotation

import kotlin.test.Test
import kotlin.test.assertEquals

class SeeThroughMessageTest {
    @Test fun oneLayer() {
        assertEquals("Ink layer hidden", seeThroughLabel(setOf(Layer.Ink)))
        assertEquals("Edit layer hidden", seeThroughLabel(setOf(Layer.Edit)))
        assertEquals("Text layer hidden", seeThroughLabel(setOf(Layer.Text)))
    }

    @Test fun twoLayersInOrder() {
        assertEquals("Ink and Edit layers hidden", seeThroughLabel(setOf(Layer.Edit, Layer.Ink)))
        assertEquals("Ink and Text layers hidden", seeThroughLabel(setOf(Layer.Text, Layer.Ink)))
        assertEquals("Edit and Text layers hidden", seeThroughLabel(setOf(Layer.Text, Layer.Edit)))
    }

    @Test fun threeLayers() = assertEquals("Ink, Edit and Text layers hidden", seeThroughLabel(Layer.entries.reversed().toSet()))

    @Test fun noLayersGivesNoText() = assertEquals("", seeThroughLabel(emptySet()))
}
