package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.joker.defthand.feature.ai.api.database.entity.AiCloudModelEntity
import kotlinx.coroutines.flow.Flow

/**
 * 云端模型 DAO。
 *
 * @author Joker.X
 */
@Dao
interface AiCloudModelDao {

    /**
     * 用最新列表替换整表。
     *
     * @param models 云端模型列表
     * @author Joker.X
     */
    @Transaction
    suspend fun replaceAll(models: List<AiCloudModelEntity>) {
        clear()
        insertAll(models)
    }

    /**
     * 写入云端模型列表。
     *
     * @param models 云端模型列表
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(models: List<AiCloudModelEntity>)

    /**
     * 清空表。
     *
     * @author Joker.X
     */
    @Query("DELETE FROM ai_cloud_model")
    suspend fun clear()

    /**
     * 读取全部云端模型，按排序权重升序。
     *
     * @return 云端模型列表
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_cloud_model ORDER BY sort ASC")
    suspend fun queryAll(): List<AiCloudModelEntity>

    /**
     * 观察全部云端模型，按排序权重升序。
     *
     * @return 云端模型列表 Flow
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_cloud_model ORDER BY sort ASC")
    fun observeAll(): Flow<List<AiCloudModelEntity>>
}
