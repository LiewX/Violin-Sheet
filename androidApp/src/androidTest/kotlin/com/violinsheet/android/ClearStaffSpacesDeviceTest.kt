package com.violinsheet.android

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Deletes one Sheet's cached staff spaces (PageStaffSpace rows; detection data, not the user's), so a tablet check can
 * watch its Pages be detected again. Touches no other table. Argument `sheet`: the Sheet id. Run with
 * `source scripts/device.sh; device_test ClearStaffSpacesDeviceTest -e sheet 5`.
 */
@RunWith(AndroidJUnit4::class)
class ClearStaffSpacesDeviceTest {
    @Test
    fun clearStaffSpaces() {
        val sheet = InstrumentationRegistry.getArguments().getString("sheet")?.toLongOrNull()
            ?: error("pass -e sheet <id>")
        val path = InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath("violinsheet.db").path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.delete("PageStaffSpace", "sheetId = ?", arrayOf(sheet.toString()))
        }
    }
}
