package com.violinsheet.core.data.text

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.violinsheet.core.data.Sheet

@Entity(
    tableName = "TextBox",
    foreignKeys = [ForeignKey(entity = Sheet::class, parentColumns = ["id"], childColumns = ["sheetId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sheetId")],
)
class TextBoxRow(
    @PrimaryKey val id: Long,
    val sheetId: Long,
    val pageIndex: Int,
    val x: Float,
    val y: Float,
    val width: Float?,
    val text: String,
    val italic: Boolean,
    val size: Float,
    val colour: Int,
    val link: String?,
)
