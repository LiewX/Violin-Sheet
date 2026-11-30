package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.sign

/** Bravura's engraving defaults (staff spaces): a slur's thickness in the middle and at its tips. */
private const val MID_THICKNESS = 0.22f
private const val END_THICKNESS = 0.1f

/** Points along the curve for its bounds and hit tests. */
private const val SAMPLES = 32

/** Shortest slur placed (Page points): a drag shorter than this places nothing (SPECS: endpoints at least 2 pt apart). */
internal const val MIN_SLUR_LENGTH = 2f

/** The radius (Page points) of the dot a slur's pending start shows as, at [space] Page points per staff space. */
internal fun pendingDotRadius(space: Float): Float = 1.5f * MID_THICKNESS * space

/** The printed-music arch height formula h = 2·(2/π)·atan(π·0.25·L/4) staff spaces (SPECS, item 5; #16 Q15, Q19). */
private const val MAX_ARCH = 2f
private const val ARCH_RISE = 0.25f

/**
 * The arch height (Page points) of a slur whose chord is [length] Page points, at [space] Page points per staff space:
 * h = 2·(2/π)·atan(π·0.25·L/4) staff spaces for L = the length in staff spaces. About 0.48 sp at L = 2, 1.28 sp at
 * L = 8, rising towards 2 sp. Computed when drawing, never stored (the stored bend is the direction only).
 */
internal fun archHeight(length: Float, space: Float): Float {
    if (space <= 0f) return 0f
    val l = length / space
    return MAX_ARCH * (2f / PI.toFloat()) * atan(PI.toFloat() * ARCH_RISE * l / 4f) * space
}

/** The direction a stored [bend] means: +1 above (also 0 or null), −1 below; an old stored magnitude by its sign. */
internal fun directionOf(bend: Float?): Float = if (bend != null && bend < 0f) -1f else 1f

/**
 * A slur (or tie) on the Page, Page points: from [start] to [end], arching above ([direction] +1) or below (−1) the
 * chord along its normal that points up the Page (on a vertical chord, above is to the left). [space] is Page points
 * per staff space × the Symbol's scale; it sets the thickness and, with the chord's length, the arch height
 * ([archHeight]). The curve is a cubic Bézier whose midpoint lies exactly [bend] off the chord.
 */
internal class SlurShape(override val start: Offset, override val end: Offset, direction: Float, val space: Float) : EndShape {
    /** +1 above, −1 below. */
    val direction: Float = if (direction < 0f) -1f else 1f

    /** The signed arch height (Page points): positive above, from the chord's length ([archHeight]). */
    val bend: Float = this.direction * archHeight((end - start).getDistance(), space)

    /** Thickness at the middle of the arch. */
    val midThickness = MID_THICKNESS * space

    /** Thickness at the tips. */
    val endThickness = END_THICKNESS * space

    /** Unit normal of the chord, pointing up the Page (y < 0), or left for a vertical chord; up for a zero chord. */
    val normal: Offset = run {
        val d = end - start
        val length = d.getDistance()
        if (length == 0f) return@run Offset(0f, -1f)
        val n = Offset(d.y, -d.x) / length
        if (n.y < 0f || (n.y == 0f && n.x < 0f)) n else -n
    }

    /** The two inner control points of the curve with arch height [bend]. */
    fun controls(bend: Float = this.bend): Pair<Offset, Offset> {
        val d = end - start
        val lift = normal * (4f / 3f * bend)
        return Pair(start + d / 4f + lift, start + d * (3f / 4f) + lift)
    }

    /** The middle of the arch: [bend] off the chord's midpoint. */
    val apex: Offset get() = (start + end) / 2f + normal * bend

    /**
     * The arch height of the crescent's inner edge: [midThickness] flatter than the curve (less where the arch is that
     * flat), so the drawn arch is that thick in the middle and the tip stroke ([endThickness]) rounds it off.
     */
    val innerBend: Float get() = bend - sign(bend) * (midThickness - endThickness).coerceAtMost(abs(bend))

    /** [SAMPLES] + 1 points along the curve with arch height [bend], start to end. */
    fun samples(bend: Float = this.bend): List<Offset> {
        val (c1, c2) = controls(bend)
        return (0..SAMPLES).map { i -> cubic(start, c1, c2, end, i.toFloat() / SAMPLES) }
    }

    /** The distance from [point] to the curve (its centre line, through the samples). */
    fun distanceTo(point: Offset): Float = samples().zipWithNext { a, b -> segmentDistance(point, a, b) }.min()

    /** Whether a pen of [reach] Page points at [point] touches the drawn arch (not the space under it, #16 Q7). */
    override fun touches(point: Offset, reach: Float): Boolean = distanceTo(point) <= midThickness / 2 + reach

    /** Its start, end and direction dots (#16 Q3). */
    override val handles: List<SlurHandle> get() = SlurHandle.entries

    /**
     * Where [handle]'s dot is. The direction dot sits outside the arch, away from the notes (#16 Q14): off the apex by
     * half the middle thickness plus [outside] Page points (the drawn dot's radius and a gap, on screen).
     */
    override fun dot(handle: SlurHandle, outside: Float): Offset = when (handle) {
        SlurHandle.Start -> start
        SlurHandle.End -> end
        SlurHandle.Direction -> apex + normal * (direction * (midThickness / 2 + outside))
    }

    /** The curve's bounds widened by half the middle thickness: what its frame and move limit surround. */
    override val bounds: Rect
        get() {
            val points = samples()
            val half = midThickness / 2
            return Rect(points.minOf { it.x } - half, points.minOf { it.y } - half, points.maxOf { it.x } + half, points.maxOf { it.y } + half)
        }

    companion object {
        /** [symbol], a slur, at [space] Page points per staff space (its Page's Symbol scale). */
        fun of(symbol: Symbol, space: Float) = SlurShape(
            Offset(symbol.x, symbol.y),
            Offset(symbol.endX ?: symbol.x, symbol.endY ?: symbol.y),
            directionOf(symbol.bend),
            space * symbol.scale,
        )
    }
}

/** The distance from [p] to the segment [a]–[b] (a slur's samples, a hairpin's lines). */
internal fun segmentDistance(p: Offset, a: Offset, b: Offset): Float {
    val d = b - a
    val lengthSquared = d.getDistanceSquared()
    if (lengthSquared == 0f) return (p - a).getDistance()
    val t = (((p.x - a.x) * d.x + (p.y - a.y) * d.y) / lengthSquared).coerceIn(0f, 1f)
    return (p - (a + d * t)).getDistance()
}

private fun cubic(p0: Offset, p1: Offset, p2: Offset, p3: Offset, t: Float): Offset {
    val u = 1 - t
    return p0 * (u * u * u) + p1 * (3 * u * u * t) + p2 * (3 * u * t * t) + p3 * (t * t * t)
}
