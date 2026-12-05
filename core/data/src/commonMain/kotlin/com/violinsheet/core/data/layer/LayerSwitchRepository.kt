package com.violinsheet.core.data.layer

import androidx.room.Dao
import androidx.room.Query
import com.violinsheet.core.data.OrderedWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred

@Dao
interface LayerSwitchDao {
    @Query("SELECT hiddenLayers FROM Sheet WHERE id = :sheetId")
    suspend fun hiddenLayers(sheetId: Long): Int?

    @Query("UPDATE Sheet SET hiddenLayers = :mask WHERE id = :sheetId")
    suspend fun setHiddenLayers(sheetId: Long, mask: Int)
}

interface LayerSwitchStore {
    suspend fun hiddenLayers(sheetId: Long): Int

    fun saveHiddenLayers(sheetId: Long, mask: Int): Deferred<Unit>
}

class LayerSwitchRepository(private val dao: LayerSwitchDao, scope: CoroutineScope) : LayerSwitchStore {
    private val work = OrderedWork(scope)

    override suspend fun hiddenLayers(sheetId: Long): Int =
        work.inOrder { dao.hiddenLayers(sheetId) ?: 0 }.await()

    override fun saveHiddenLayers(sheetId: Long, mask: Int): Deferred<Unit> =
        work.inOrder { dao.setHiddenLayers(sheetId, mask) }
}
