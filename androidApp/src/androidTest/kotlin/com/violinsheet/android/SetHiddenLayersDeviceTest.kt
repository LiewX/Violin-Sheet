package com.violinsheet.android

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SetHiddenLayersDeviceTest {
    private val testSheets = setOf("Test Etude", "Test Spread", "Test Music", "Test Paper")

    @Test
    fun setHiddenLayers() {
        val args = InstrumentationRegistry.getArguments()
        val sheet = args.getString("sheet")?.toLongOrNull() ?: error("pass -e sheet <id>")
        val expectName = args.getString("expectName") ?: error("pass -e expectName <name>")
        check(expectName in testSheets) { "'$expectName' is not a test Sheet" }
        val mask = args.getString("mask")?.toIntOrNull()
        val linkId = args.getString("linkId")?.toLongOrNull()
        val url = args.getString("url")
        check(mask != null || linkId != null) { "pass -e mask <0-7> and/or -e linkId <Text box id> -e url <url>" }
        check(mask == null || mask in 0..7) { "mask $mask is not 0-7" }
        check((linkId == null) == (url == null)) { "linkId and url go together" }
        val path = InstrumentationRegistry.getInstrumentation().targetContext.getDatabasePath("violinsheet.db").path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val name = db.rawQuery("select name from Sheet where id = ?", arrayOf(sheet.toString())).use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            check(name == expectName) { "Sheet $sheet is '$name', not '$expectName'; nothing changed" }
            if (mask != null) {
                val rows = db.update("Sheet", ContentValues().apply { put("hiddenLayers", mask) }, "id = ?", arrayOf(sheet.toString()))
                check(rows == 1) { "updated $rows Sheets" }
            }
            if (linkId != null) {
                val rows = db.update("TextBox", ContentValues().apply { put("link", url) }, "id = ? and sheetId = ?", arrayOf(linkId.toString(), sheet.toString()))
                check(rows == 1) { "updated $rows Text boxes" }
            }
        }
    }
}
