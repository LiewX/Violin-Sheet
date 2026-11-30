package com.violinsheet.feature.annotation.edit.symbol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SymbolKindTest {
    @Test fun storedNamesAreUniqueAndRoundTrip() {
        assertEquals(SymbolKind.entries.size, SymbolKind.entries.map { it.stored }.toSet().size)
        SymbolKind.entries.forEach { assertEquals(it, SymbolKind.fromStored(it.stored)) }
        assertNull(SymbolKind.fromStored("articulation.marcato"))
    }

    @Test fun groupsListTheirKindsInToolbarOrder() {
        assertEquals(
            listOf("articulation.tenuto", "articulation.staccato", "articulation.accent", "articulation.fermata"),
            SymbolGroup.Articulation.kinds.map { it.stored },
        )
        assertEquals(listOf("bowing.down", "bowing.up", "bowing.retake"), SymbolGroup.Bowing.kinds.map { it.stored })
        assertEquals(
            listOf("dynamic.pp", "dynamic.p", "dynamic.mp", "dynamic.mf", "dynamic.f", "dynamic.ff", "dynamic.sfz", "dynamic.fp"),
            SymbolGroup.Dynamic.kinds.map { it.stored },
        )
    }

    @Test fun everyBoxIsNonEmptyAndEveryKindIsLabelled() {
        SymbolKind.entries.forEach {
            if (it.shape == SymbolShape.Glyph) assertTrue(it.box.width > 0f && it.box.height > 0f, it.stored)
            assertTrue(it.label.isNotBlank(), it.stored)
            assertTrue(it.stored.startsWith(it.group.name.lowercase() + ".") || it.stored == it.group.name.lowercase(), it.stored)
        }
        assertEquals("Fingering 3", SymbolKind.Fingering3.label)
    }

    @Test fun theSlurGroupHasOneSlurKindStoredAsSlur() {
        assertEquals(listOf(SymbolKind.Slur), SymbolGroup.Slur.kinds)
        assertEquals(SymbolKind.Slur, SymbolKind.fromStored("slur"))
        assertEquals(SymbolShape.Slur, SymbolKind.Slur.shape)
    }

    @Test fun theHairpinGroupHasCrescendoThenDecrescendo() {
        assertEquals(listOf(SymbolKind.HairpinCrescendo, SymbolKind.HairpinDecrescendo), SymbolGroup.Hairpin.kinds)
        assertEquals(SymbolKind.HairpinCrescendo, SymbolKind.fromStored("hairpin.crescendo"))
        assertEquals(SymbolKind.HairpinDecrescendo, SymbolKind.fromStored("hairpin.decrescendo"))
        assertEquals(SymbolShape.Hairpin, SymbolKind.HairpinCrescendo.shape)
        assertEquals(SymbolShape.Hairpin, SymbolKind.HairpinDecrescendo.shape)
    }

    @Test fun groupRepresentativesMatchTheirKinds() {
        mapOf(
            SymbolGroup.Articulation to SymbolKind.ArticulationAccent,
            SymbolGroup.Bowing to SymbolKind.BowingDown,
            SymbolGroup.Dynamic to SymbolKind.DynamicMF,
        ).forEach { (group, kind) ->
            assertEquals(kind.codepoint, group.representative)
            assertEquals(kind.box, group.representativeBox)
        }
    }
}
