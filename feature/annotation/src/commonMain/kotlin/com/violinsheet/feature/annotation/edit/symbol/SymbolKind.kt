package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Rect

/**
 * A Page's staff space in Page points, the unit Symbol glyphs are sized in (SMuFL: em = 4 staff spaces). The standard
 * size until #15 gives each Page its own Symbol scale; a Symbol's `scale` is relative to it. A fingering digit is
 * about one staff space tall, so about 5 pt at scale 1.
 */
const val STANDARD_STAFF_SPACE = 5f

/**
 * How a kind is placed and drawn: one glyph at a point; a [Slur] (or tie), a curve between two endpoints (x, y the start,
 * endX, endY the end, the sign of bend its direction; the arch height is computed from the length); or a [Hairpin], two
 * straight lines between two endpoints at one height (endY = y, bend null; the opening is computed from the length).
 */
enum class SymbolShape { Glyph, Slur, Hairpin }

/**
 * A Symbol that can be placed: its [stored] name (Symbol.kind), its [group], its SMuFL [codepoint] in Bravura and its
 * glyph [box] in staff spaces, y down, from the glyph origin; [label] is its accessible name in the toolbar.
 */
enum class SymbolKind(
    val stored: String,
    val label: String,
    val group: SymbolGroup,
    val codepoint: Int,
    val box: Rect,
    val shape: SymbolShape = SymbolShape.Glyph,
) {
    // Boxes from Bravura 1.482 (the bundled OTF's version), glyph bounds in staff spaces (= Bravura.json
    // glyphBBoxes), y flipped: left = SW.x, top = -NE.y, right = NE.x, bottom = -SW.y. [label] is the accessible name.
    Fingering0("fingering.0", "Fingering 0", SymbolGroup.Fingering, 0xED10, Rect(0.08f, -1.004f, 0.94f, 0.004f)),
    Fingering1("fingering.1", "Fingering 1", SymbolGroup.Fingering, 0xED11, Rect(0.08f, -1.016f, 0.548f, 0f)),
    Fingering2("fingering.2", "Fingering 2", SymbolGroup.Fingering, 0xED12, Rect(0.08f, -1.012f, 0.888f, 0.012f)),
    Fingering3("fingering.3", "Fingering 3", SymbolGroup.Fingering, 0xED13, Rect(0.08f, -1.008f, 0.82f, 0f)),
    Fingering4("fingering.4", "Fingering 4", SymbolGroup.Fingering, 0xED14, Rect(0.08f, -1.012f, 0.864f, -0.004f)),

    // The "Above" forms: the user places them where they want, nothing flips them.
    ArticulationTenuto("articulation.tenuto", "Tenuto", SymbolGroup.Articulation, 0xE4A4, Rect(-0.004f, -0.192f, 1.352f, 0f)),
    ArticulationStaccato("articulation.staccato", "Staccato", SymbolGroup.Articulation, 0xE4A2, Rect(0f, -0.336f, 0.336f, 0f)),
    ArticulationAccent("articulation.accent", "Accent", SymbolGroup.Articulation, 0xE4A0, Rect(0f, -0.98f, 1.356f, -0.004f)),
    ArticulationFermata("articulation.fermata", "Fermata", SymbolGroup.Articulation, 0xE4C0, Rect(0.012f, -1.316f, 2.42f, 0.012f)),

    BowingDown("bowing.down", "Down-bow", SymbolGroup.Bowing, 0xE610, Rect(0f, -1.272f, 1.248f, 0f)),
    BowingUp("bowing.up", "Up-bow", SymbolGroup.Bowing, 0xE612, Rect(0.004f, -1.98f, 0.996f, -0.004f)),
    // SMuFL has no retake glyph; the conventional mark is a comma (breathMarkComma) above the staff.
    BowingRetake("bowing.retake", "Retake", SymbolGroup.Bowing, 0xE4CE, Rect(0.004f, -1.004f, 0.608f, -0.008f)),

    DynamicPP("dynamic.pp", "pp", SymbolGroup.Dynamic, 0xE52B, Rect(-0.328f, -1.096f, 2.912f, 0.568f)),
    DynamicP("dynamic.p", "p", SymbolGroup.Dynamic, 0xE520, Rect(-0.356f, -1.096f, 1.464f, 0.568f)),
    DynamicMP("dynamic.mp", "mp", SymbolGroup.Dynamic, 0xE52C, Rect(-0.08f, -1.096f, 3.3f, 0.568f)),
    DynamicMF("dynamic.mf", "mf", SymbolGroup.Dynamic, 0xE52D, Rect(-0.08f, -1.724f, 3.272f, 0.66f)),
    DynamicF("dynamic.f", "f", SymbolGroup.Dynamic, 0xE522, Rect(-0.564f, -1.776f, 1.456f, 0.608f)),
    DynamicFF("dynamic.ff", "ff", SymbolGroup.Dynamic, 0xE52F, Rect(-0.54f, -1.776f, 2.44f, 0.608f)),
    DynamicSfz("dynamic.sfz", "sfz", SymbolGroup.Dynamic, 0xE539, Rect(0f, -1.776f, 2.932f, 0.608f)),
    DynamicFP("dynamic.fp", "fp", SymbolGroup.Dynamic, 0xE534, Rect(-0.564f, -1.776f, 2.476f, 0.608f)),

    // A tie is drawn the same way, shorter and flatter (#16 Q1). No glyph: drawn and sized by SlurShape.
    Slur("slur","Slur", SymbolGroup.Slur, SymbolShape.Slur),

    // No glyph: drawn and sized by HairpinShape; the kind is the direction (#17).
    HairpinCrescendo("hairpin.crescendo", "Crescendo", SymbolGroup.Hairpin, SymbolShape.Hairpin),
    HairpinDecrescendo("hairpin.decrescendo", "Decrescendo", SymbolGroup.Hairpin, SymbolShape.Hairpin),
    ;

    /** A kind with no glyph ([codepoint] and [box] unused). */
    constructor(stored: String, label: String, group: SymbolGroup, shape: SymbolShape) : this(stored, label, group, 0, Rect.Zero, shape)

    /** This kind's glyph box on the Page: [box] × staff space × [scale], centred on ([x], [y]), Page points. */
    fun boxOnPage(x: Float, y: Float, scale: Float, staffSpace: Float = STANDARD_STAFF_SPACE): Rect {
        val halfWidth = box.width * staffSpace * scale / 2
        val halfHeight = box.height * staffSpace * scale / 2
        return Rect(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight)
    }

    companion object {
        private val byStored = entries.associateBy { it.stored }

        /** The kind stored as [stored]; null for one this version doesn't know (kept, never shown). */
        fun fromStored(stored: String): SymbolKind? = byStored[stored]
    }
}

/**
 * The Symbol groups, in the spec's order. [representative] is the SMuFL codepoint the toolbar shows for the group
 * (12-21-ui-decisions 2B), [representativeBox] its glyph box as in [SymbolKind.box]; both null for Slur and Hairpin,
 * which the toolbar draws as path icons.
 */
enum class SymbolGroup(val representative: Int?, val representativeBox: Rect?) {
    // Boxes from Bravura.json as for SymbolKind; Fingering's is Fingering1's, copied (referencing it would make the
    // two enums' initialisers depend on each other).
    Fingering(0xED11, Rect(0.08f, -1.016f, 0.548f, 0f)), // "1"
    Articulation(0xE4A0, Rect(0f, -0.98f, 1.356f, -0.004f)), // articAccentAbove
    Bowing(0xE610, Rect(0f, -1.272f, 1.248f, 0f)), // stringsDownBow
    Dynamic(0xE52D, Rect(-0.08f, -1.724f, 3.272f, 0.66f)), // dynamicMF
    Slur(null, null),
    Hairpin(null, null),
    ;

    /** The kinds in this group, in toolbar order; empty for a group not built yet. */
    val kinds: List<SymbolKind> get() = SymbolKind.entries.filter { it.group == this }
}
