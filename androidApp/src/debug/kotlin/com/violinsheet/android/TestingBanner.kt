package com.violinsheet.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow

private const val ACTION = "com.violinsheet.debug.TESTING"

// Process-level, so a rotation (Activity recreation) mid-script keeps the label.
private val testing = MutableStateFlow(false)

/**
 * Debug builds only: a red, blinking "Hands off: testing" chip below the status bar, over every screen, while a
 * device-check script runs. The receiver is exported so `adb shell` can reach it. `device.sh` switches it with
 * `am broadcast -a com.violinsheet.debug.TESTING --ez on true|false`.
 */
@Composable
fun TestingBanner() {
    val context = LocalContext.current
    val on by testing.collectAsState()
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                testing.value = intent.getBooleanExtra("on", false)
            }
        }
        context.registerReceiver(receiver, IntentFilter(ACTION), Context.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    if (!on) return
    val alpha by rememberInfiniteTransition(label = "testing").animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "testingAlpha",
    )
    // Just below the status bar and the camera cutout (both zero in the Sheet viewer, whose bars are hidden, so the cutout
    // inset still keeps it clear of the camera), as a chip with its own background so it shows over any screen.
    Box(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)).padding(top = 8.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text(
            "Hands off: testing",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .alpha(alpha)
                .background(Color(0xFFD32F2F), RoundedCornerShape(50))
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clearAndSetSemantics {},
        )
    }
}
