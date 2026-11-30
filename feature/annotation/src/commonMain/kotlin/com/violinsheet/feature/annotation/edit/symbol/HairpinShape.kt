package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.violinsheet.core.data.symbol.Symbol
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/** A hairpin's line thickness (staff spaces): 0.8 pt at 5 pt per staff space. */
private const val LINE_THICKNESS = 0.16f

/** Shortest hairpin placed (staff spaces): a shorter drag beyond the tap slop places one this long ([hairpinEnd]). */
internal const val MIN_HAIRPIN_LENGTH = 1f

/** The opening formula w = 1.25·(2/π)·atan(π·L/8) staff spaces (SPECS, item 6; #17). */
private const val MAX_OPENING = 1.25f
private const val OPENING_RISE = 8f

/**
 * The opening (Page points) of a hairpin [length] Page points long, at [space] Page points per staff space:
 * w = 1.25·(2/π)·atan(π·L/8) staff spaces for L = the length in staff spaces. About 0.53 sp at L = 2, 0.93 sp at L = 6,
 * rising towards 1.25 sp. Computed when drawing, never stored. 0 for no staff space.
 */
internal fun hairpinOpening(length: Float, space: Float): Float {
    if (space <= 0f) return 0f
    val l = length / space
    return MAX_OPENING * (2f / PI.toFloat()) * atan(PI.toFloat() * l / OPENING_RISE) * space
}

/**
 * A hairpin's end x (Page points) for the pen at [pen], its start at [origin]: the pen's x within the tap slop [reach]
 * (a tap: the placement stays a pending start), else at least [MIN_HAIRPIN_LENGTH] staff spaces ([space] Page points
 * each) from the start, on the pen's side.
 */
internal fun hairpinEnd(origin: Float, pen: Float, reach: Float, space: Float): Float {
    val d = pen - origin
    if (abs(d) <= reach) return pen
    return origin + sign(d) * max(abs(d), MIN_HAIRPIN_LENGTH * space)
}

/**
 * A hairpin on the Page, Page points: two straight lines from a closed [tip] to an open end [opening] wide, at the
 * height of [start]. The geometry reads only left and right, never the stored order: a [crescendo]'s tip is at the left,
 * a decrescendo's at the right, so the start and end stay the points the user put down. [space] is Page points per staff
 * space × the Symbol's scale; it sets the [thickness] and, with the length, the [opening].
 */
internal class HairpinShape(
    override val start: Offset,
    override val end: Offset,
    val crescendo: Boolean,
    val space: Float,
) : EndShape {
    val y: Float = start.y
    val left: Float = min(start.x, end.x)
    val right: Float = max(start.x, end.x)
    val length: Float = right - left
    val opening: Float = hairpinOpening(length, space)
    val thickness: Float = LINE_THICKNESS * space

    val tip = Offset(if (crescendo) left else right, y)
    private val openX = if (crescendo) right else left
    val openTop = Offset(openX, y - opening / 2)
    val openBottom = Offset(openX, y + opening / 2)

    /** The drawn polyline: open top → tip → open bottom. */
    val lines: List<Offset> = listOf(openTop, tip, openBottom)

    /** The distance from [point] to the lines' centre. */
    fun distanceTo(point: Offset): Float = min(segmentDistance(point, tip, openTop), segmentDistance(point, tip, openBottom))

    /** Whether a pen of [reach] Page points at [point] touches the drawn lines (the eraser: not the wedge between them). */
    override fun touches(point: Offset, reach: Float): Boolean = distanceTo(point) <= thickness / 2 + reach

    /** Its start and end dots only: no direction dot (the kind is the direction) and no corners (#17). */
    override val handles: List<SlurHandle> get() = listOf(SlurHandle.Start, SlurHandle.End)

    /** Where [handle]'s dot is: on the centre line at that end, [outside] unused. A hairpin has no direction dot. */
    override fun dot(handle: SlurHandle, outside: Float): Offset = when (handle) {
        SlurHandle.Start -> Offset(start.x, y)
        SlurHandle.End -> Offset(end.x, y)
        SlurHandle.Direction -> error("a hairpin has no direction dot")
    }

    /** Whether [point] is between the two lines (a tap there selects the hairpin). */
    fun insideWedge(point: Offset): Boolean =
        length > 0f && point.x in left..right && abs(point.y - y) <= (opening / 2) * abs(point.x - tip.x) / length

    /** The lines' bounds widened by half the thickness (round caps and joins): what its frame and move limit surround. */
    override val bounds: Rect
        get() {
            val half = thickness / 2
            return Rect(left - half, y - opening / 2 - half, right + half, y + opening / 2 + half)
        }

    companion object {
        /** [symbol], a hairpin, at [space] Page points per staff space (its Page's Symbol scale). */
        fun of(symbol: Symbol, space: Float) = HairpinShape(
            Offset(symbol.x, symbol.y),
            Offset(symbol.endX ?: symbol.x, symbol.y),
            SymbolKind.fromStored(symbol.kind) == SymbolKind.HairpinCrescendo,
            space * symbol.scale,
        )
    }
}

/** A hairpin's kind turned round, crescendo ↔ decrescendo (an end dragged past the other end, #17); any other kind itself. */
internal val SymbolKind.inverted: SymbolKind
    get() = when (this) {
        SymbolKind.HairpinCrescendo -> SymbolKind.HairpinDecrescendo
        SymbolKind.HairpinDecrescendo -> SymbolKind.HairpinCrescendo
        else -> this
    }
