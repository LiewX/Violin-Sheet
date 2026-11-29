package com.violinsheet.core.ink

import androidx.compose.ui.Modifier

/**
 * Hides the platform's own pointer under a hovering pen (Samsung's dot) over this element and everything in it, so only
 * the app's size circle shows (SPECS: Ink mode → Size cursor). Fingers and a mouse are untouched.
 */
expect fun Modifier.hideStylusPointer(): Modifier
