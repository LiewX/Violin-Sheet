package com.violinsheet.android

import android.content.Intent
import android.graphics.Bitmap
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
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The size cursor under a hovering pen (adb can't hover, so this injects stylus hover events). For each case it takes a
 * screenshot and measures the circle as the pixels that differ from a screenshot taken with the pen away: the radius
 * (distance of the farthest differing pixel from the tip) and the count. Results and the screenshots go to the app's
 * external files dir (`/sdcard/Android/data/com.violinsheet/files/hover/`); pull them with adb. Draws nothing.
 * Arguments: `sheet` (default "Test Etude"). Run with `source scripts/device.sh; device_test HoverCursorDeviceTest`.
 */
@RunWith(AndroidJUnit4::class)
class HoverCursorDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val args = InstrumentationRegistry.getArguments()
    private val out = File(instrumentation.targetContext.getExternalFilesDir(null), "hover").apply { mkdirs() }
    private val results = StringBuilder()

    private fun hover(x: Float, y: Float, buttons: Int = 0, exit: Boolean = false) {
        val start = SystemClock.uptimeMillis()
        // The pen ends at x + 8: a hover that doesn't move sends no Move event, as a real pen's tremor always does.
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
        Thread.sleep(400)
    }

    private fun shot(name: String): Bitmap {
        val file = File(out, "$name.png")
        device.takeScreenshot(file)
        return BitmapFactory.decodeFile(file.path)
    }

    /** Radius and count of the pixels differing from [base] near ([x], [y]). */
    private fun measure(label: String, base: Bitmap, now: Bitmap, x: Float, y: Float): Pair<Float, Int> {
        var far = 0.0
        var count = 0
        val reach = 300
        for (py in (y.toInt() - reach)..(y.toInt() + reach)) for (px in (x.toInt() - reach)..(x.toInt() + reach)) {
            if (px !in 0 until now.width || py !in 0 until now.height) continue
            if (base.getPixel(px, py) != now.getPixel(px, py)) {
                count++
                far = maxOf(far, hypot(px - x.toDouble(), py - y.toDouble()))
            }
        }
        results.appendLine("$label radius=${"%.1f".format(far)} pixels=$count")
        return far.toFloat() to count
    }

    @Test
    fun circleFollowsToolAndHides() {
        val sheet = args.getString("sheet") ?: "Test Etude"
        val context = instrumentation.targetContext
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        device.wait(Until.findObject(By.text(sheet)), 5_000)?.click() ?: error("Sheet \"$sheet\" not in the list")
        val page = device.wait(Until.findObject(By.descStartsWith("Page 1 of")), 5_000) ?: error("no Page")
        device.findObject(By.desc("Pen")).click()
        device.waitForIdle()
        val x = page.visibleBounds.centerX().toFloat() // hover() ends 8 px right of it
        val tipX = x + 8f
        val y = page.visibleBounds.centerY().toFloat()
        try {
            hover(x, y, exit = true)
            val base = shot("base")

            hover(x, y)
            val pen = measure("1 pen", base, shot("1-pen"), tipX, y)
            hover(x, y, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY)
            val erase = measure("2 side button", base, shot("2-button"), tipX, y)
            hover(x, y)
            hover(x, y, exit = true)
            val gone = measure("3 after exit", base, shot("3-exit"), tipX, y)

            device.findObject(By.desc("Lasso")).click()
            device.waitForIdle()
            val baseLasso = shot("base-lasso")
            hover(x, y)
            val lasso = measure("4 lasso", baseLasso, shot("4-lasso"), tipX, y)
            hover(x, y, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY)
            val lassoErase = measure("4b lasso + button", baseLasso, shot("4b-lasso-button"), tipX, y)
            hover(x, y, exit = true)

            device.findObject(By.desc("Edit mode")).click()
            device.waitForIdle()
            val baseEdit = shot("base-edit")
            hover(x, y)
            val edit = measure("5 edit mode", baseEdit, shot("5-edit"), tipX, y)
            hover(x, y, exit = true)

            assertTrue("no pen circle", pen.second > 10)
            assertTrue("no eraser circle", erase.second > 50)
            assertTrue("eraser same size as pen", erase.first != pen.first)
            assertTrue("circle after exit: ${gone.second}", gone.second < 5)
            assertEquals("lasso shows a circle", 0, lasso.second)
            assertTrue("lasso + button shows no eraser circle", lassoErase.second > 50)
            assertEquals("edit mode shows a circle", 0, edit.second)
        } finally {
            // Leave the tablet in Ink mode with the Pen, as it was.
            device.findObject(By.desc("Ink mode"))?.click()
            device.waitForIdle()
            device.findObject(By.desc("Pen"))?.click()
            device.waitForIdle()
            File(out, "results.txt").writeText(results.toString())
        }
    }
}
