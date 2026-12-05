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
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Holding the S Pen side button erases, and the pen draws again once it is released. adb can't hold the button, so
 * this injects stylus events carrying BUTTON_STYLUS_PRIMARY. It only drives the pen: check the result in the database
 * (the stroke under the first swipe is erased or cut, a new pen stroke from the second swipe is there).
 * Arguments: `sheet` (default "Test Etude"), `eraseX` (or `eraseFromX`, `eraseToX`), `eraseFromY`, `eraseToY`, `drawY`
 * in screen pixels; `target` (All, Symbols or Ink, set with the Eraser); `undoAfterMs` to tap Undo that long after the
 * erase; `tool` (default Pen; any other tool skips the second swipe); `selectX`, `selectY` (default `eraseFromY`) to
 * pen-tap there after the tool is chosen; `hover` true to measure the size circle into
 * `/sdcard/Android/data/com.violinsheet.debug/files/side-button/results.txt`.
 * `runs` replaces tool, target and the swipe with several runs in one launch: `tool/target/fromX,fromY,toX,toY`
 * joined by `+` (no spaces, no `;`: adb shell splits there; target `-` leaves the Eraser alone), e.g.
 * `Symbol/All/1000,500,1100,500+Cover/All/900,600,1000,600`.
 * Run with `source scripts/device.sh; device_test SideButtonEraseDeviceTest`.
 */
@RunWith(AndroidJUnit4::class)
class SideButtonEraseDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val args = InstrumentationRegistry.getArguments()
    private val out = File(instrumentation.targetContext.getExternalFilesDir(null), "side-button").apply { mkdirs() }
    private val results = StringBuilder()

    private fun arg(name: String, default: Float) = args.getString(name)?.toFloat() ?: default

    @Test
    fun sideButtonErasesWhileHeldThenPenDrawsAgain() {
        val sheet = args.getString("sheet") ?: "Test Etude"
        val context = instrumentation.targetContext
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        device.wait(Until.findObject(By.text(sheet)), 5_000)?.click() ?: error("Sheet \"$sheet\" not in the list")
        assertNotNull(device.wait(Until.findObject(By.descStartsWith("Page 1 of")), 5_000))
        val runs = args.getString("runs")
        if (runs == null) {
            val x = arg("eraseX", 1650f)
            val fromY = arg("eraseFromY", 450f)
            erase(
                args.getString("tool") ?: "Pen", args.getString("target"), arg("eraseFromX", x), fromY,
                arg("eraseToX", x), arg("eraseToY", 550f), args.getString("selectX")?.toFloat(), arg("selectY", fromY),
            )
            return
        }
        for (run in runs.split("+")) {
            val parts = run.split("/")
            check(parts.size == 3) { "run '$run' is not tool/target/fromX,fromY,toX,toY" }
            val p = parts[2].split(",").map { it.toFloat() }
            check(p.size == 4) { "run '$run' needs four numbers in the swipe" }
            try {
                erase(parts[0], parts[1].takeIf { it != "-" }, p[0], p[1], p[2], p[3], null, p[1])
            } catch (e: Throwable) {
                throw AssertionError("run '$run': $e", e)
            }
        }
    }

    private fun erase(tool: String, target: String?, fromX: Float, fromY: Float, toX: Float, toY: Float, selectX: Float?, selectY: Float) {
        val measuring = args.getString("hover") == "true"
        if (target != null) {
            device.findObject(By.desc("Eraser")).click()
            repeat(3) {
                device.waitForIdle()
                if (device.findObject(By.desc("Target $target"))?.isChecked != true) device.findObject(By.desc("Eraser")).click()
            }
            device.waitForIdle()
            assertTrue("target $target not reached", device.findObject(By.desc("Target $target"))?.isChecked == true)
            if (measuring) {
                hover(fromX, fromY, exit = true)
                val base = shot("eraser-base")
                hover(fromX, fromY)
                measure("eraser-hover", base, shot("eraser-hover"), fromX + 8f, fromY)
                hover(fromX, fromY, exit = true)
            }
        }
        device.findObject(By.desc(tool)).click()
        device.waitForIdle()
        selectX?.let { sx ->
            stylusSwipe(sx, selectY, sx, selectY, buttons = 0)
            Thread.sleep(1_000)
            shot("selected")
        }

        try {
            var base: Bitmap? = null
            var radius = 0f
            if (measuring) {
                hover(fromX, fromY, exit = true)
                base = shot("base")
                hover(fromX, fromY, buttons = MotionEvent.BUTTON_STYLUS_PRIMARY)
                radius = measure("button-hover", base, shot("button-hover"), fromX + 8f, fromY)
                hover(fromX, fromY, exit = true)
                measure("button-hover-exit", base, shot("button-hover-exit"), fromX + 8f, fromY)
            }
            stylusSwipe(fromX, fromY, toX, toY, MotionEvent.BUTTON_STYLUS_PRIMARY) { midX, midY ->
                if (base != null) measure("mid-erase", base, shot("mid-erase"), midX, midY, ring = radius)
            }
            Thread.sleep(500)
            if (base != null) measure("after-lift", base, shot("after-lift"), toX, toY, ring = radius)
            val undoAfter = arg("undoAfterMs", 0f).toLong()
            if (undoAfter > 0) {
                Thread.sleep(undoAfter)
                device.findObject(By.desc("Undo")).click()
                Thread.sleep(1_000)
            }
            if (tool == "Pen") {
                val y = arg("drawY", 300f)
                stylusSwipe(1000f, y, 1400f, y, buttons = 0)
                Thread.sleep(500)
            }
            // The toolbar shows the pen again after the button is released (Compose reports a selected Choice as checked).
            assertTrue("$tool not chosen after release", device.findObject(By.desc(tool)).isChecked)
        } finally {
            if (measuring) File(out, "results.txt").writeText(results.toString())
        }
    }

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
        send(MotionEvent.ACTION_HOVER_EXIT, start)
        if (!exit) {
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

    private fun measure(label: String, base: Bitmap, now: Bitmap, x: Float, y: Float, ring: Float = 0f): Float {
        var far = 0.0
        var count = 0
        val reach = 300
        for (py in (y.toInt() - reach)..(y.toInt() + reach)) for (px in (x.toInt() - reach)..(x.toInt() + reach)) {
            if (px !in 0 until now.width || py !in 0 until now.height) continue
            val d = hypot(px - x.toDouble(), py - y.toDouble())
            // On a ring, only its top and bottom arcs count: the erased stroke runs through its sides.
            if (ring > 0f && (abs(d - ring) > 3 || abs(py - y) < ring / 2)) continue
            if (base.getPixel(px, py) != now.getPixel(px, py)) {
                count++
                far = maxOf(far, d)
            }
        }
        results.appendLine("$label radius=${"%.1f".format(far)} pixels=$count")
        return far.toFloat()
    }

    private fun stylusSwipe(fromX: Float, fromY: Float, toX: Float, toY: Float, buttons: Int, atMiddle: (Float, Float) -> Unit = { _, _ -> }) {
        val down = SystemClock.uptimeMillis()
        val steps = 20
        fun send(action: Int, at: Long, x: Float, y: Float) {
            val properties = MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_STYLUS
            }
            val coords = MotionEvent.PointerCoords().apply {
                this.x = x
                this.y = y
                pressure = 0.5f
                size = 0.01f
            }
            val event = MotionEvent.obtain(
                down, at, action, 1, arrayOf(properties), arrayOf(coords), 0,
                if (action == MotionEvent.ACTION_UP) 0 else buttons, 1f, 1f, 0, 0,
                InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_TOUCHSCREEN, 0,
            )
            instrumentation.uiAutomation.injectInputEvent(event, true)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, down, fromX, fromY)
        var at = down
        for (i in 1..steps) {
            val t = i / steps.toFloat()
            val x = fromX + (toX - fromX) * t
            val y = fromY + (toY - fromY) * t
            at += 10L
            send(MotionEvent.ACTION_MOVE, at, x, y)
            if (i == steps / 2) {
                Thread.sleep(300)
                atMiddle(x, y)
                at = SystemClock.uptimeMillis()
            }
        }
        send(MotionEvent.ACTION_UP, at + 10L, toX, toY)
    }
}
