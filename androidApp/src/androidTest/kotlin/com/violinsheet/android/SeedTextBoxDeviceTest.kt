package com.violinsheet.android

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SeedTextBoxDeviceTest {
    private val testSheets = setOf("Test Etude", "Test Spread", "Test Music", "Test Paper")

    @Test
    fun seedTextBox() {
        val args = InstrumentationRegistry.getArguments()
        val sheet = args.getString("sheet")?.toLongOrNull() ?: error("pass -e sheet <id>")
        val expectName = args.getString("expectName") ?: error("pass -e expectName <name>")
        check(expectName in testSheets) { "'$expectName' is not a test Sheet" }
        val x = args.getString("x")?.toFloatOrNull() ?: error("pass -e x <Page x>")
        val y = args.getString("y")?.toFloatOrNull() ?: error("pass -e y <Page y>")
        val page = args.getString("page")?.toIntOrNull() ?: 0
        val text = (args.getString("text") ?: error("pass -e text <text>")).replace('_', ' ')
        check(text.isNotBlank()) { "text is blank" }
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val path = instrumentation.targetContext.getDatabasePath("violinsheet.db").path
        SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val name = db.rawQuery("select name from Sheet where id = ?", arrayOf(sheet.toString())).use {
                if (it.moveToFirst()) it.getString(0) else null
            }
            check(name == expectName) { "Sheet $sheet is '$name', not '$expectName'; nothing seeded" }
            var id = System.currentTimeMillis() * 1000
            while (db.rawQuery("select 1 from TextBox where id = ?", arrayOf(id.toString())).use { it.moveToFirst() }) id++
            val row = ContentValues().apply {
                put("id", id)
                put("sheetId", sheet)
                put("pageIndex", page)
                put("x", x)
                put("y", y)
                putNull("width")
                put("text", text)
                put("italic", 0)
                put("size", 9f)
                put("colour", 0xFF000000.toInt())
                putNull("link")
            }
            check(db.insertOrThrow("TextBox", null, row) == id) { "insert gave another row id" }
            instrumentation.sendStatus(0, Bundle().apply { putString("seededId", id.toString()) })
        }
    }
}
