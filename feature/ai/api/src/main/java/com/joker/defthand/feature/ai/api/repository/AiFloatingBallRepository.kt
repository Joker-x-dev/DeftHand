package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.datastore.AiFloatingBallStoreDataSource
import com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 悬浮球开关与停靠位置仓库。
 *
 * 收敛设置页与悬浮球覆盖层共用的持久化入口。
 *
 * @param dataSource 悬浮球本地数据源
 * @author Joker.X
 */
@Singleton
class AiFloatingBallRepository @Inject constructor(
    private val dataSource: AiFloatingBallStoreDataSource,
) {

    /**
     * 读取悬浮球开关。
     *
     * @return 是否启用悬浮球
     */
    suspend fun getEnabled(): Boolean = dataSource.readEnabled()

    /**
     * 保存悬浮球开关。
     *
     * @param enabled 是否启用悬浮球
     */
    suspend fun saveEnabled(enabled: Boolean) {
        dataSource.writeEnabled(enabled)
    }

    /**
     * 读取悬浮球停靠位置。
     *
     * @return 停靠位置
     */
    suspend fun getPosition(): AiFloatingBallPosition = dataSource.readPosition().normalized()

    /**
     * 保存悬浮球停靠位置。
     *
     * @param position 停靠位置
     */
    suspend fun savePosition(position: AiFloatingBallPosition) {
        dataSource.writePosition(position.normalized())
    }
}
