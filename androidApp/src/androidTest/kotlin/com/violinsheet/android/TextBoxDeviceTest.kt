package com.violinsheet.android

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextBoxDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val args = InstrumentationRegistry.getArguments()

    private fun arg(name: String) = args.getString(name)?.toFloat() ?: error("argument $name missing")

    @Test
    fun doubleTapTypesAndSideButtonTapSelects() {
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
        val box = arg("boxX") to arg("boxY")
        val empty = arg("emptyX") to arg("emptyY")

        tap(box)
        Thread.sleep(400)
        tap(box)
        Thread.sleep(1_000)
        type("Q")

        tap(empty)
        Thread.sleep(1_000)
        tap(box)
        Thread.sleep(150)
        tap(box)
        Thread.sleep(1_000)
        type("X")
        tap(empty)
        Thread.sleep(1_000)

        tap(box, MotionEvent.BUTTON_STYLUS_PRIMARY)
        Thread.sleep(150)
        tap(box)
        Thread.sleep(1_000)
        type("Y")
        tap(empty)
        Thread.sleep(1_500)
    }

    private fun type(text: String) {
        device.executeShellCommand("input text $text")
        Thread.sleep(1_000)
    }

    private fun tap(at: Pair<Float, Float>, buttons: Int = 0) {
        val (x, y) = at
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, time: Long) {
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
                down, time, action, 1, arrayOf(properties), arrayOf(coords), 0,
                if (action == MotionEvent.ACTION_UP) 0 else buttons, 1f, 1f, 0, 0,
                InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_TOUCHSCREEN, 0,
            )
            instrumentation.uiAutomation.injectInputEvent(event, true)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, down)
        send(MotionEvent.ACTION_UP, down + 30)
    }
}
