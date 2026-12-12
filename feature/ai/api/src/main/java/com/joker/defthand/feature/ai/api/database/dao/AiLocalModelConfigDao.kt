package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.joker.defthand.feature.ai.api.database.entity.AiLocalModelConfigEntity
import kotlinx.coroutines.flow.Flow

/**
 * 端侧模型个性化设置 DAO。
 *
 * @author Joker.X
 */
@Dao
interface AiLocalModelConfigDao {

    /**
     * 写入或更新一条个性化设置。
     *
     * @param entity 个性化设置
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AiLocalModelConfigEntity)

    /**
     * 删除指定模型的个性化设置（恢复默认）。
     *
     * @param modelId 模型标识
     * @author Joker.X
     */
    @Query("DELETE FROM ai_local_model_config WHERE modelId = :modelId")
    suspend fun deleteById(modelId: String)

    /**
     * 读取全部个性化设置。
     *
     * @return 个性化设置列表
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_local_model_config")
    suspend fun queryAll(): List<AiLocalModelConfigEntity>

    /**
     * 观察全部个性化设置。
     *
     * @return 个性化设置列表 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_local_model_config")
    fun observeAll(): Flow<List<AiLocalModelConfigEntity>>
}
