package com.joker.defthand.feature.ai.api.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.joker.defthand.feature.ai.api.database.entity.AiSettingsEntity

/**
 * AI 模式运行参数 DAO（单行）。
 *
 * @author Joker.X
 */
@Dao
interface AiSettingsDao {

    /**
     * 写入或更新运行参数。
     *
     * @param entity 运行参数
     * @author Joker.X
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AiSettingsEntity)

    /**
     * 读取运行参数。
     *
     * @return 运行参数，未保存时为 null
     * @author Joker.X
     */
    @Query("SELECT * FROM ai_settings WHERE id = 0 LIMIT 1")
    suspend fun query(): AiSettingsEntity?
}
