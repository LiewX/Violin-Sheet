package com.violinsheet.android

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TextZoomDeviceTest {
    private val testSheets = setOf("Test Etude", "Test Spread", "Test Music", "Test Paper")

    @Test
    fun zoomAndShoot() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val args = InstrumentationRegistry.getArguments()
        val sheet = args.getString("sheet") ?: error("pass -e sheet <name>")
        check(sheet in testSheets) { "'$sheet' is not a test Sheet" }
        val percent = args.getString("percent")?.toFloatOrNull() ?: 0.35f
        val context = instrumentation.targetContext
        context.startActivity(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        val row = device.wait(Until.findObject(By.text(sheet)), 5_000)
        assertNotNull("Sheet \"$sheet\" not in the list", row)
        row.click()
        val page = device.wait(Until.findObject(By.descStartsWith("Page 1 of")), 5_000)
        assertNotNull(page)
        page.pinchOpen(percent)
        assertNotNull("pinch didn't zoom", device.wait(Until.findObject(By.descContains("zoomed")), 2_000))
        Thread.sleep(1_500)
        device.takeScreenshot(File(context.getExternalFilesDir(null), "text-zoom.png"))
    }
}
