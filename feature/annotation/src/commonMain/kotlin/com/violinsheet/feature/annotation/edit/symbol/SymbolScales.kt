package com.violinsheet.feature.annotation.edit.symbol

import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.SymbolScaleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** How long the shown Pages must stay before one is detected: the visible renders and pre-renders are queued first. */
internal const val DETECT_SETTLE_MILLIS = 500L

/** The Sheet factor's slider: 50–200 % in 5 % steps (SPECS: Edit mode, Size). */
internal val SYMBOL_SCALE_RANGE = 0.5f..2f
internal const val SYMBOL_SCALE_STEP = 0.05f

/** [value] on the nearest 5 % step within [SYMBOL_SCALE_RANGE]; whole hundredths, so 100 % is exactly 1f. */
internal fun snapSymbolScale(value: Float): Float = ((value * 20).roundToInt() * 5 / 100f).coerceIn(SYMBOL_SCALE_RANGE)

/** The slider's label: "120 %". */
internal fun symbolScaleLabel(scale: Float): String = "${(scale * 100).roundToInt()} %"

/**
 * Finds each Page's staff space for one open Sheet: loads the stored ones and the Sheet's factor, detects a Page the
 * first time it is shown and stores the result, so each Page costs one detection ever. Results go to [onSpaces] (every
 * Page with a staff so far; a Page with none is left out, so it keeps the standard size) and the factor to [onScale].
 *
 * Detection never delays a page turn: it waits until the shown Pages have rested [DETECT_SETTLE_MILLIS], runs one Page at
 * a time, and skips Pages no longer shown by their turn (fast flipping doesn't pile up renders). A detection that throws
 * isn't stored, nor retried until the Sheet is opened again. All state is touched only in [scope] (the main thread).
 */
@OptIn(FlowPreview::class)
internal class SymbolScales(
    private val sheetId: Long,
    private val repository: SymbolScaleRepository,
    /** Page [pageIndex]'s staff space in Page points, or null for no reliable staff; [pageSize] in points. */
    private val detect: suspend (pageIndex: Int, pageSize: Size) -> Float?,
    private val scope: CoroutineScope,
    private val onSpaces: (Map<Int, Float>) -> Unit,
    private val onScale: (Float) -> Unit,
) {
    private val shown = MutableStateFlow(emptyMap<Int, Size>())

    /** Pages detected, now or on an earlier open: the staff space, or null for no staff. */
    private val known = HashMap<Int, Float?>()

    /** Pages whose detection threw while this Sheet is open. */
    private val failed = HashSet<Int>()

    /** Loads the stored spaces and factor, then detects shown Pages as they come. Call once. */
    fun start() {
        scope.launch {
            orNull { repository.staffSpaces(sheetId) }?.let { known.putAll(it) }
            pushSpaces()
            onScale(orNull { repository.symbolScale(sheetId) } ?: 1f)
            shown.debounce(DETECT_SETTLE_MILLIS).collect { detectShown() }
        }
    }

    /** Queues saving the Sheet's factor [scale], snapped to the slider's steps; 100% is stored as null. */
    fun save(scale: Float): Deferred<Unit> =
        repository.saveSymbolScale(sheetId, snapSymbolScale(scale).takeIf { it != 1f })

    /** The Pages on screen now, with their sizes in points. */
    fun pagesShown(pages: Map<Int, Size>) {
        shown.value = pages
    }

    private suspend fun detectShown() {
        while (true) {
            val (page, size) = shown.value.entries.sortedBy { it.key }
                .firstOrNull { it.key !in known && it.key !in failed }?.toPair() ?: return
            val space = try {
                detect(page, size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed += page
                continue
            }
            known[page] = space
            // A failed save only costs a detection on the next open; the result is used now either way.
            repository.saveStaffSpace(sheetId, page, space)
            pushSpaces()
            // The next Page waits again, so renders asked for in the meantime (a turn) go first.
            delay(DETECT_SETTLE_MILLIS)
        }
    }

    private fun pushSpaces() {
        onSpaces(buildMap { known.forEach { (page, space) -> if (space != null) put(page, space) } })
    }

    private inline fun <T> orNull(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}
