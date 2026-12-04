package com.violinsheet.android

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextKeyboardDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val args = InstrumentationRegistry.getArguments()
    private val hover = args.getString("hover") != "false"
    private val backByGesture = args.getString("back") != "key"
    private val seen = mutableListOf<String>()
    private val expected = mutableListOf<String>()

    @Test
    fun keyboardOpensAfterPenTaps() {
        val sheet = args.getString("sheet") ?: "Test Etude"
        require(sheet.startsWith("Test ")) { "test Sheets only" }
        val context = instrumentation.targetContext
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        device.wait(Until.findObject(By.text(sheet)), 5_000)?.click() ?: error("Sheet \"$sheet\" not in the list")
        assertNotNull(device.wait(Until.findObject(By.descStartsWith("Page 1 of")), 5_000))
        (device.wait(Until.findObject(By.desc("Text")), 5_000) ?: error("no Text tool")).click()
        device.waitForIdle()
        Thread.sleep(1_000)
        val width = device.displayWidth.toFloat()
        val height = device.displayHeight.toFloat()
        val box = width * 0.45f to height * 0.6f
        val inField = box.first + 12f to box.second + 14f
        val empty = width * 0.45f to height * 0.18f

        tap(box)
        report("place", true)
        type("ab")
        back()
        report("back", false)
        type("c")
        tap(inField)
        report("penTap", true)
        type("d")
        back()
        report("backAgain", false)
        device.click(inField.first.toInt(), inField.second.toInt())
        report("fingerTap", true)
        type("e")
        tap(empty)
        report("closed", false)

        tap(box)
        Thread.sleep(100)
        tap(box, approach = false)
        report("doubleTap", true)
        tap(empty)
        report("closedAgain", false)
        assertEquals(expected.joinToString(), seen.joinToString())
    }

    private fun back() {
        if (backByGesture) {
            val y = (device.displayHeight / 2)
            device.swipe(1, y, device.displayWidth / 4, y, 20)
        } else {
            device.pressBack()
        }
        Thread.sleep(1_000)
    }

    private fun report(step: String, shouldShow: Boolean) {
        Thread.sleep(1_500)
        val dump = device.executeShellCommand("dumpsys input_method")
        val shown = Regex("mInputShown=(\\w+)").find(dump)?.groupValues?.get(1) ?: "?"
        seen += "$step=$shown"
        expected += "$step=$shouldShow"
        android.util.Log.i("KeyboardCheck", "$step shown=$shown")
        instrumentation.sendStatus(0, Bundle().apply { putString("stream", "KEYBOARD $step shown=$shown\n") })
    }

    private fun type(text: String) {
        device.executeShellCommand("input text $text")
        Thread.sleep(500)
    }

    private fun tap(at: Pair<Float, Float>, approach: Boolean = true) {
        val (x, y) = at
        if (hover && approach) {
            val start = SystemClock.uptimeMillis()
            send(MotionEvent.ACTION_HOVER_ENTER, start, start, x - 30f, y - 30f, 0f)
            for (i in 1..6) {
                Thread.sleep(16)
                val now = SystemClock.uptimeMillis()
                send(MotionEvent.ACTION_HOVER_MOVE, now, now, x - 30f + i * 5f, y - 30f + i * 5f, 0f)
            }
            val now = SystemClock.uptimeMillis()
            send(MotionEvent.ACTION_HOVER_EXIT, now, now, x, y, 0f)
        }
        val down = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, down, down, x, y, 0.5f)
        Thread.sleep(40)
        send(MotionEvent.ACTION_UP, down, SystemClock.uptimeMillis(), x, y, 0.5f)
    }

    private fun send(action: Int, down: Long, time: Long, x: Float, y: Float, pressure: Float) {
        val properties = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_STYLUS
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            this.pressure = pressure
            size = 0.01f
        }
        val event = MotionEvent.obtain(
            down, time, action, 1, arrayOf(properties), arrayOf(coords), 0, 0, 1f, 1f, 0, 0,
            InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        instrumentation.uiAutomation.injectInputEvent(event, true)
        event.recycle()
    }
}
