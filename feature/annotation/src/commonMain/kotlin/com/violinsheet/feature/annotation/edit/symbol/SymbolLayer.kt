package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.violinsheet.core.data.symbol.Symbol
import com.violinsheet.feature.annotation.edit.EditSelection
import com.violinsheet.core.ink.PagePlacement

/** The em each glyph is laid out at once (screen px); drawing scales it, so a zoom never lays it out again. */
private const val REFERENCE_EM = 100f

/** SMuFL: the em is four staff spaces. */
private const val SPACES_PER_EM = 4f

private const val FADED_ALPHA = 0.3f

/**
 * The [symbols] on the Pages at [placements], in their printed look (Bravura), each glyph box centred on the Symbol's
 * point, in its colour. The [selection]'s Symbols are drawn where its drag preview puts them, and the Symbol being placed
 * ([placing]) on top of all, each at its Page's Symbol scale [space]. Symbols of a kind this version doesn't know are
 * never held (SymbolEditing.loaded), and are skipped here too.
 */
@Composable
internal fun SymbolLayer(
    placements: List<PagePlacement>,
    symbols: List<Symbol>,
    selection: EditSelection?,
    placing: Symbol?,
    /** A slur's start after its first tap, drawn as a dot on top. */
    pendingStart: PendingStart?,
    /** Each Page's Symbol scale; a new lookup (a changed scale) redraws. */
    space: SymbolSpace,
    faded: Set<Long>,
    modifier: Modifier = Modifier,
) {
    val font = rememberSymbolFont()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // One layout per kind, made the first time it is drawn; a new font (loaded) or density starts afresh.
    val layouts = remember(font, measurer, density) { HashMap<SymbolKind, TextLayoutResult>() }
    val style = remember(font, density) { TextStyle(fontFamily = font, fontSize = with(density) { REFERENCE_EM.toSp() }) }
    val slurPath = remember { Path() }
    val hairpinPath = remember { Path() }
    Canvas(modifier) {
        for (symbol in if (placing == null) symbols else symbols + placing) {
            val kind = SymbolKind.fromStored(symbol.kind) ?: continue
            val page = placements.firstOrNull { it.pageIndex == symbol.pageIndex } ?: continue
            val preview = selection?.takeIf { symbol.id in it.ids }?.preview
            // Drawn pushed inside its Page (#33): a slider-grown or legacy Symbol at the edge shows whole.
            val base = drawnOn(symbol, page.pageSize, space)
            val colour = Color(symbol.colour).let { if (symbol.id in faded) it.copy(alpha = it.alpha * FADED_ALPHA) else it }
            if (kind.shape != SymbolShape.Glyph) {
                val reshaped = selection?.reshaped?.takeIf { it.id == symbol.id }
                val shown = reshaped ?: if (preview == null) base else transformed(base, preview)
                val symbolSpace = space(symbol.pageIndex)
                if (kind.shape == SymbolShape.Hairpin) {
                    drawHairpin(HairpinShape.of(shown, symbolSpace), page, colour,hairpinPath)
                } else {
                    drawSlur(SlurShape.of(shown, symbolSpace), page, colour,slurPath)
                }
                continue
            }
            val layout = layouts.getOrPut(kind) {
                measurer.measure(kind.codepoint.toChar().toString(), style, overflow = TextOverflow.Visible)
            }
            val centre = Offset(base.x, base.y).let { preview?.apply(it) ?: it }
            val scale = base.scale * (preview?.scale ?: 1f)
            // Screen px per layout px.
            val k = page.scale * space(symbol.pageIndex) * scale * SPACES_PER_EM / REFERENCE_EM
            val spacePx = REFERENCE_EM / SPACES_PER_EM
            // The box centre in the layout: from the glyph origin (left end of the baseline), y down.
            val boxCentre = Offset(kind.box.center.x * spacePx, layout.firstBaseline + kind.box.center.y * spacePx)
            val screen = page.toScreen(centre)
            translate(screen.x - boxCentre.x * k, screen.y - boxCentre.y * k) {
                scale(k, k, pivot = Offset.Zero) {
                    drawText(layout, color = colour)
                }
            }
        }
        // drawSlur and drawHairpin draw nothing this short, so the second tap's slur still within the slop leaves the dot showing.
        val pending = pendingStart ?: return@Canvas
        val page = placements.firstOrNull { it.pageIndex == pending.pageIndex } ?: return@Canvas
        drawCircle(Color(pending.colour), pendingDotRadius(space(pending.pageIndex)) * page.scale, page.toScreen(pending.point))
    }
}

/**
 * [shape] on [page] in [colour], engraved: a crescent between the curve and a flatter one inside it, outlined with
 * the tip thickness and round caps, so the arch is [SlurShape.midThickness] thick in the middle and round at the tips.
 * Nothing for a slur shorter than [MIN_SLUR_LENGTH] (a placement still within the tap slop).
 */
private fun DrawScope.drawSlur(shape: SlurShape, page: PagePlacement, colour: Color, path: Path) {
    if ((shape.end - shape.start).getDistance() < MIN_SLUR_LENGTH) return
    val (o1, o2) = shape.controls()
    val (i1, i2) = shape.controls(shape.innerBend)
    fun s(p: Offset) = page.toScreen(p)
    path.reset()
    s(shape.start).let { path.moveTo(it.x, it.y) }
    path.cubicTo(s(o1).x, s(o1).y, s(o2).x, s(o2).y, s(shape.end).x, s(shape.end).y)
    path.cubicTo(s(i2).x, s(i2).y, s(i1).x, s(i1).y, s(shape.start).x, s(shape.start).y)
    path.close()
    drawPath(path, colour)
    drawPath(path, colour, style = Stroke(width = shape.endThickness * page.scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * [shape] on [page] in [colour]: its two lines open top → tip → open bottom, [HairpinShape.thickness] wide with round
 * caps and join (what its bounds allow for). Nothing for one shorter than [MIN_SLUR_LENGTH] (a placement still within
 * the tap slop: the same 2 pt threshold as a slur's, shared on purpose).
 */
private fun DrawScope.drawHairpin(shape: HairpinShape, page: PagePlacement, colour: Color, path: Path) {
    if (shape.length < MIN_SLUR_LENGTH) return
    path.reset()
    shape.lines.map { page.toScreen(it) }.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
    drawPath(path, colour, style = Stroke(width = shape.thickness * page.scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
