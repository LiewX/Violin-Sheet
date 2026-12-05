package com.violinsheet.core.data

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import com.violinsheet.core.data.ink.InkDao
import com.violinsheet.core.data.ink.InkStrokeRow
import com.violinsheet.core.data.layer.LayerSwitchDao
import com.violinsheet.core.data.settings.SettingDao
import com.violinsheet.core.data.settings.SettingValue
import com.violinsheet.core.data.symbol.CoverRow
import com.violinsheet.core.data.symbol.PageStaffSpaceRow
import com.violinsheet.core.data.symbol.SymbolDao
import com.violinsheet.core.data.symbol.SymbolRow
import com.violinsheet.core.data.symbol.SymbolScaleDao
import com.violinsheet.core.data.text.TextBoxRow

@Database(
    entities = [Sheet::class, SettingValue::class, InkStrokeRow::class, SymbolRow::class, PageStaffSpaceRow::class, CoverRow::class, TextBoxRow::class],
    version = 11,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // Sheet.deletedAt
        AutoMigration(from = 2, to = 3), // Sheet.advanceByOne
        AutoMigration(from = 3, to = 4), // SettingValue
        AutoMigration(from = 4, to = 5), // InkStroke
        AutoMigration(from = 5, to = 6), // InkStroke.tool
        AutoMigration(from = 6, to = 7), // Symbol
        AutoMigration(from = 7, to = 8), // PageStaffSpace, Sheet.symbolScale
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11), // Sheet.hiddenLayers
    ],
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sheetDao(): SheetDao

    abstract fun settingDao(): SettingDao

    abstract fun inkDao(): InkDao

    abstract fun symbolDao(): SymbolDao

    abstract fun symbolScaleDao(): SymbolScaleDao

    abstract fun layerSwitchDao(): LayerSwitchDao
}

// Room's KSP processor generates the actual for each target.
@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}
