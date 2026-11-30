package com.violinsheet.core.data.symbol

/**
 * A placed Symbol, as stored. Positions are in Page points.
 *
 * @property id From the app's shared stroke ids, so unique app-wide; order by id = placing order.
 * @property kind The stored kind name (e.g. `fingering.3`, `hairpin.crescendo`). The feature resolves it; an unknown kind is kept as is.
 * @property x Centre of the Symbol's glyph box; for a slur (or hairpin) its start.
 * @property y Centre of the Symbol's glyph box; for a slur (or hairpin) its start.
 * @property scale Factor on the Page's Symbol scale (1 = standard size); a slur's thickness and arch height.
 * @property colour ARGB.
 * @property endX Second endpoint of a tie, slur or hairpin; null for a glyph.
 * @property endY Second endpoint of a tie, slur or hairpin; null for a glyph.
 * @property bend A slur's direction by its sign only: +1 arches above the chord (up the Page), −1 below; 0 or null
 *   reads as above (its arch height is computed from its length, never stored); null for a hairpin (its opening is
 *   computed from its length) and a glyph.
 */
data class Symbol(
    val id: Long,
    val pageIndex: Int,
    val kind: String,
    val x: Float,
    val y: Float,
    val scale: Float = 1f,
    val colour: Int,
    val endX: Float? = null,
    val endY: Float? = null,
    val bend: Float? = null,
)
