package com.violinsheet.android

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LayerHoverDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val args = InstrumentationRegistry.getArguments()
    private val out = File(instrumentation.targetContext.getExternalFilesDir(null), "layerhover").apply { mkdirs() }
    private val results = StringBuilder()

    private fun hover(x: Float, y: Float, buttons: Int = 0, exit: Boolean = false) {
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, at: Long, dx: Float = 8f) {
            val properties = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_STYLUS }
            val coords = MotionEvent.PointerCoords().apply { this.x = x + dx; this.y = y; pressure = 0f; size = 0.01f }
            val event = MotionEvent.obtain(
                start, at, action, 1, arrayOf(properties), arrayOf(coords), 0, buttons, 1f, 1f, 0, 0,
                InputDevice.SOURCE_STYLUS, 0,
            )
            instrumentation.uiAutomation.injectInputEvent(event, true)
            event.recycle()
        }
        if (exit) {
            send(MotionEvent.ACTION_HOVER_EXIT, start)
        } else {
            send(MotionEvent.ACTION_HOVER_EXIT, start)
            send(MotionEvent.ACTION_HOVER_ENTER, start + 5, 0f)
            for (i in 1..8) send(MotionEvent.ACTION_HOVER_MOVE, start + 5 + i * 20L, i.toFloat())
        }
        Thread.sleep(600)
    }

    private fun red(name: String, px: Int, py: Int): Int {
        val file = File(out, "$name.png")
        device.takeScreenshot(file)
        val value = android.graphics.Color.red(BitmapFactory.decodeFile(file.path).getPixel(px, py))
        results.appendLine("$name red=$value")
        return value
    }

    @Test
    fun buttonHoverWakesInk() {
        val sheet = args.getString("sheetName") ?: "Test Etude"
        val px = args.getString("px")?.toIntOrNull() ?: error("pass -e px")
        val py = args.getString("py")?.toIntOrNull() ?: error("pass -e py")
        val hx = args.getString("hx")?.toFloatOrNull() ?: error("pass -e hx")
        val hy = args.getString("hy")?.toFloatOrNull() ?: error("pass -e hy")
        check(sheet in setOf("Test Etude", "Test Spread", "Test Music", "Test Paper")) { "'$sheet' is not a test Sheet" }
        val context = instrumentation.targetContext
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        device.wait(Until.findObject(By.text(sheet)), 5_000)?.click() ?: error("Sheet \"$sheet\" not in the list")
        device.wait(Until.findObject(By.descStartsWith("Page 1 of")), 5_000) ?: error("no Page")
        try {
            device.findObject(By.desc("Pen")).click()
            device.waitForIdle()
            hover(hx, hy, exit = true)
            val before = red("1-before", px, py)
            hover(hx, hy)
            val noButton = red("2-hover-no-button", px, py)
            hover(hx, hy, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY)
            val held = red("3-hover-button", px, py)
            hover(hx, hy, exit = true)
            val afterExit = red("4-exit", px, py)
            assertTrue("1: stroke pixel is paper before: $before", before >= 235)
            assertTrue("2: hover without the button changes nothing: $noButton", noButton >= 235)
            assertTrue("3: button hover shows see-through: $held", held in 60..95)
            assertTrue("4: after exit still see-through: $afterExit", afterExit in 60..95)
        } finally {
            File(out, "results.txt").writeText(results.toString())
        }
    }
}
