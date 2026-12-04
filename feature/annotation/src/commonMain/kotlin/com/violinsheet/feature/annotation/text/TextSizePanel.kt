package com.violinsheet.feature.annotation.text

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.violinsheet.feature.settings.StepSlider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.math.roundToInt

private val SLIDER_LENGTH = 200.dp
private val SLIDER_THICKNESS = 48.dp

@Composable
internal fun TextSizePanel(text: TextModeState, sizes: List<Flow<Any?>>) {
    val style = text.style
    val shown by remember(text, sizes) {
        combine(listOf(text.boxes, text.selection, text.typing, style.next) + sizes) { style.shownPercent() }
    }.collectAsState(initial = style.shownPercent())
    var dragging by remember { mutableStateOf(false) }
    val finish = {
        if (dragging) {
            dragging = false
            style.endSizing()
        }
    }
    DisposableEffect(style) { onDispose { finish() } }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$shown %", style = MaterialTheme.typography.labelLarge)
        Box(Modifier.size(SLIDER_THICKNESS, SLIDER_LENGTH), contentAlignment = Alignment.Center) {
            StepSlider(
                shown.coerceIn(MIN_SIZE_PERCENT, MAX_SIZE_PERCENT).toFloat(),
                MIN_SIZE_PERCENT.toFloat()..MAX_SIZE_PERCENT.toFloat(),
                SIZE_PERCENT_STEP.toFloat(),
                onValueChange = {
                    if (!dragging) {
                        style.startSizing()
                        dragging = true
                    }
                    style.sizeTo(it.roundToInt())
                },
                modifier = Modifier.requiredSize(SLIDER_LENGTH, SLIDER_THICKNESS)
                    .graphicsLayer { rotationZ = -90f }
                    .semantics { contentDescription = "Text size slider" },
                onValueChangeFinished = finish,
            )
        }
    }
}
