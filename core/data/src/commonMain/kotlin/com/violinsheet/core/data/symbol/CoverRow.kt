package com.violinsheet.core.data.symbol

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.violinsheet.core.data.Sheet

@Entity(
    tableName = "Cover",
    foreignKeys = [ForeignKey(entity = Sheet::class, parentColumns = ["id"], childColumns = ["sheetId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("sheetId")],
)
class CoverRow(
    @PrimaryKey val id: Long,
    val sheetId: Long,
    val pageIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val colour: Int,
)
