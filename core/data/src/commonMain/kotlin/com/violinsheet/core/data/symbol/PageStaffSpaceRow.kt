package com.violinsheet.core.data.symbol

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.violinsheet.core.data.Sheet

/**
 * A Page's detected staff space in Page points, so each Page is detected once ever. [staffSpace] null: detected, no
 * staff found (the standard size). No row: not detected yet. Deleted with its Sheet.
 */
@Entity(
    tableName = "PageStaffSpace",
    primaryKeys = ["sheetId", "pageIndex"],
    foreignKeys = [ForeignKey(entity = Sheet::class, parentColumns = ["id"], childColumns = ["sheetId"], onDelete = ForeignKey.CASCADE)],
)
class PageStaffSpaceRow(
    val sheetId: Long,
    val pageIndex: Int,
    val staffSpace: Float?,
)

@Dao
interface SymbolScaleDao {
    @Query("SELECT * FROM PageStaffSpace WHERE sheetId = :sheetId")
    suspend fun staffSpaces(sheetId: Long): List<PageStaffSpaceRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStaffSpace(row: PageStaffSpaceRow)

    @Query("SELECT symbolScale FROM Sheet WHERE id = :sheetId")
    suspend fun symbolScale(sheetId: Long): Float?

    @Query("UPDATE Sheet SET symbolScale = :scale WHERE id = :sheetId")
    suspend fun setSymbolScale(sheetId: Long, scale: Float?)
}
