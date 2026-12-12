package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.joker.defthand.feature.ai.api.database.entity.AiLocalModelEntity
import kotlinx.coroutines.flow.Flow

/**
 * 端侧本地模型 DAO。
 *
 * @author Joker.X
 */
@Dao
interface AiLocalModelDao {

    /**
     * 写入或更新一条本地模型记录。
     *
     * @param entity 本地模型记录
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AiLocalModelEntity)

    /**
     * 删除指定模型的记录。
     *
     * @param id 模型标识
     * @author Joker.X
     */
    @Query("DELETE FROM ai_local_model WHERE id = :id")
    suspend fun deleteById(id: String)

    /**
     * 读取全部本地模型，按写入时间倒序。
     *
     * @return 本地模型列表
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_local_model ORDER BY downloadedAt DESC")
    suspend fun queryAll(): List<AiLocalModelEntity>

    /**
     * 观察全部本地模型，按写入时间倒序。
     *
     * @return 本地模型列表 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_local_model ORDER BY downloadedAt DESC")
    fun observeAll(): Flow<List<AiLocalModelEntity>>
}
