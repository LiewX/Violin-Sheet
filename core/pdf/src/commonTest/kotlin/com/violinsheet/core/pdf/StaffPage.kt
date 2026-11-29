package com.violinsheet.core.pdf

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan
import kotlin.random.Random

const val WHITE = 0xFFFFFFFF.toInt()
const val INK = 0xFF000000.toInt()

/** A4 rendered at the detector's width: 1600 px over 595 pt. */
const val A4_PX_PER_PT = 1600f / 595f

/**
 * A synthetic rendered Page for the staff detector: ARGB [pixels] on [paper], with helpers that draw the shapes of
 * printed notation (staff lines, noteheads, stems, bar lines, beams) and of title pages (text, ruled lines).
 */
class StaffPage(val width: Int = 1600, val height: Int = 2263, paper: Int = WHITE, private val ink: Int = INK) {
    val pixels = IntArray(width * height) { paper }
    private val margin = (width * 0.08f).roundToInt()

    fun rect(left: Int, top: Int, right: Int, bottom: Int) {
        for (y in max(0, top) until min(height, bottom)) {
            for (x in max(0, left) until min(width, right)) pixels[y * width + x] = ink
        }
    }

    /**
     * Five lines [space] px apart, the first with its top row at [top], each [thickness] px thick, from [left] to
     * [right]; [skewDegrees] tilts the staff as a skewed scan would (drawn as stepped one-pixel columns).
     */
    fun staff(
        top: Float,
        space: Float,
        thickness: Int = 2,
        left: Int = margin,
        right: Int = width - margin,
        skewDegrees: Double = 0.0,
    ) {
        val slope = tan(skewDegrees * PI / 180)
        for (line in 0 until 5) {
            for (x in left until right) {
                val y = (top + line * space + (x - left) * slope).roundToInt()
                rect(x, y, x + 1, y + thickness)
            }
        }
    }

    /** A filled ellipse centred at ([cx], [cy]). */
    fun notehead(cx: Float, cy: Float, rx: Float, ry: Float) {
        for (y in (cy - ry).toInt()..(cy + ry).toInt() + 1) {
            for (x in (cx - rx).toInt()..(cx + rx).toInt() + 1) {
                val dx = (x + 0.5f - cx) / rx
                val dy = (y + 0.5f - cy) / ry
                if (dx * dx + dy * dy <= 1f) rect(x, y, x + 1, y + 1)
            }
        }
    }

    /**
     * Notation on a staff drawn with [staff] at [top]: a note every 3 spaces (head, stem), a bar line every 24 spaces,
     * a beam above the staff over each group of 4 notes, and a ledger-line note now and then.
     */
    fun music(top: Float, space: Float, seed: Int, left: Int = margin, right: Int = width - margin) {
        val random = Random(seed)
        var x = left + 4 * space
        var note = 0
        while (x < right - 2 * space) {
            val step = random.nextInt(-2, 11) // staff positions in half spaces, 0 = top line
            val cy = top + step * space / 2
            notehead(x, cy, space * 0.65f, space * 0.5f)
            val stemX = (x + space * 0.55f).toInt()
            rect(stemX, (top - 2.5f * space).toInt(), stemX + 2, cy.toInt())
            if (note % 4 == 3) {
                val beamTop = (top - 2.5f * space).toInt()
                rect((stemX - 9 * space).toInt(), beamTop, stemX + 2, beamTop + (space / 2).toInt())
            }
            if (step < 0) rect((x - space).toInt(), (top - space).toInt(), (x + space).toInt(), (top - space).toInt() + 2)
            if (note % 8 == 7) {
                val barX = (x + 1.5f * space).toInt()
                rect(barX, top.toInt(), barX + 2, (top + 4 * space).toInt() + 2)
            }
            x += 3 * space
            note++
        }
    }

    /** A Page of [staves] music staves, [space] px apart, starting below a header band. */
    fun musicPage(space: Float, staves: Int = 8, thickness: Int = 2, skewDegrees: Double = 0.0): StaffPage {
        val pitch = 12 * space
        for (i in 0 until staves) {
            val top = 200 + i * pitch
            if (top + 6 * space > height) break
            staff(top, space, thickness, skewDegrees = skewDegrees)
            if (skewDegrees == 0.0) music(top, space, seed = i)
        }
        return this
    }

    /** A line of text-like letter blocks [letterHeight] px tall from [left] to [right]. */
    fun textLine(top: Int, letterHeight: Int, seed: Int, left: Int = margin, right: Int = width - margin) {
        val random = Random(seed)
        var x = left
        while (x < right) {
            val letter = random.nextInt(letterHeight / 3, letterHeight)
            val rise = if (random.nextInt(4) == 0) 0 else letterHeight / 4
            rect(x, top + rise, min(right, x + letter), top + letterHeight)
            x += letter + random.nextInt(letterHeight / 6 + 1, letterHeight / 3 + 2)
            if (random.nextInt(7) == 0) x += letterHeight
        }
    }

    /** Sets a random [fraction] of the pixels to ink, as a dirty scan would. */
    fun noise(fraction: Double, seed: Int) {
        val random = Random(seed)
        for (i in pixels.indices) if (random.nextDouble() < fraction) pixels[i] = ink
    }
}
