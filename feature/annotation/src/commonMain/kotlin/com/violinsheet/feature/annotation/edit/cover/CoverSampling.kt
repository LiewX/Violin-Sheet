package com.violinsheet.feature.annotation.edit.cover

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.violinsheet.core.data.symbol.Cover
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

internal const val SAMPLE_TIMEOUT_MS = 1_000L

internal class CoverSampling(
    scope: CoroutineScope,
    private val samplePaper: suspend (pageIndex: Int, pageSize: Size, rect: Rect) -> Int,
    private val holdReads: () -> (() -> Unit),
) {
    // Outlives the ViewModel: a Sheet closed mid-sample still records and saves its step (grilled Q22).
    private val scope = CoroutineScope(scope.coroutineContext + SupervisorJob())

    var lastColour: Int? = null
        private set

    private var running = 0

    val busy: Boolean get() = running > 0

    fun sample(covers: List<Cover>, pageSize: Size, fallback: (Cover) -> Int, done: (List<Cover>) -> Unit) {
        running++
        val releaseReads = holdReads()
        scope.launch {
            try {
                val sampled = try {
                    covers.map { async { it.copy(colour = colourOf(it, pageSize) ?: fallback(it)) } }.awaitAll()
                } finally {
                    running--
                }
                done(sampled)
            } finally {
                releaseReads()
            }
        }
    }

    private suspend fun colourOf(cover: Cover, pageSize: Size): Int? {
        val colour = try {
            withTimeoutOrNull(SAMPLE_TIMEOUT_MS) { samplePaper(cover.pageIndex, pageSize, cover.rect) }
        } catch (e: CancellationException) {
            // A Page render refused by a closed document cancels only the render, not this sample.
            currentCoroutineContext().ensureActive()
            null
        } catch (e: Exception) {
            null
        }
        if (colour != null) lastColour = colour
        return colour
    }
}
