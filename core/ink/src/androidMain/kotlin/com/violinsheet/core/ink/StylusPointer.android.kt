package com.violinsheet.core.ink

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.stylusHoverIcon

// The system's empty pointer: AndroidComposeView.onResolvePointerIcon hands it to Android for a hovering stylus.
private val NoPointer = PointerIcon(android.view.PointerIcon.TYPE_NULL)

actual fun Modifier.hideStylusPointer(): Modifier = stylusHoverIcon(NoPointer, overrideDescendants = true)
