package com.violinsheet.feature.annotation.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.core.view.inputmethod.EditorInfoCompat

@OptIn(ExperimentalComposeUiApi::class)
private val NoHandwriting = PlatformTextInputInterceptor { request, nextHandler ->
    nextHandler.startInputMethod(
        PlatformTextInputMethodRequest { outAttributes ->
            request.createInputConnection(outAttributes).also {
                EditorInfoCompat.setStylusHandwritingEnabled(outAttributes, false)
            }
        },
    )
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun KeyboardInput(content: @Composable () -> Unit) = InterceptPlatformTextInput(NoHandwriting, content)
