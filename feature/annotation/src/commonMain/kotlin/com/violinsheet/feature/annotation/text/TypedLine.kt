package com.violinsheet.feature.annotation.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Rect
import com.violinsheet.feature.annotation.AnnotationViewModel

@Composable
fun typedLine(annotations: AnnotationViewModel): Pair<Int, Rect>? {
    val typing by annotations.text.typing.collectAsState()
    val line by annotations.text.cursorLine.collectAsState()
    val page = typing?.draft?.pageIndex ?: return null
    return line?.let { page to it }
}

@Composable
fun isTyping(annotations: AnnotationViewModel): Boolean =
    annotations.text.typing.collectAsState().value != null

fun AnnotationViewModel.endTyping() = text.endTyping()
