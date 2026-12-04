package com.violinsheet.android

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeleteCoversDeviceTest {
    // The same three names are in scripts/device-sheets.sh (TEST_SHEETS) and DeleteStrokesDeviceTest: change all together.
    private val testSheets = setOf("Test Etude", "Test Spread", "Test Music", "Test Paper")

    @Test
    fun deleteCovers() {
        val args = InstrumentationRegistry.getArguments()
        val sheet = args.getString("sheet")?.toLongOrNull() ?: error("pass -e sheet <id>")
        val expectName = args.getString("expectName") ?: error("pass -e expectName <name>")
        check(expectName in testSheets) { "'$expectName' is not a test Sheet" }
        val ids = args.getString("ids")?.split(",")?.map { it.trim().toLongOrNull() ?: error("bad Cover id in ids") }
        val path = InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath("violinsheet.db").path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val name = db.rawQuery("select name from Sheet where id = ?", arrayOf(sheet.toString())).use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            check(name == expectName) { "Sheet $sheet is '$name', not '$expectName'; nothing deleted" }
            db.beginTransaction()
            try {
                if (ids == null) {
                    db.delete("Cover", "sheetId = ?", arrayOf(sheet.toString()))
                } else {
                    for (id in ids) {
                        val n = db.delete("Cover", "id = ? and sheetId = ?", arrayOf(id.toString(), sheet.toString()))
                        check(n == 1) { "Cover $id is not on Sheet '$name'; nothing deleted" }
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
