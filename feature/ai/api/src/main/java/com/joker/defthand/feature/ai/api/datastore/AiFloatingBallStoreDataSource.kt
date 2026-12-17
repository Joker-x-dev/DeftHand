package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition

/**
 * 悬浮球开关与停靠位置本地数据源。
 *
 * 开关与位置属于独立偏好，使用 KV 存储，不升级数据库；缺键时返回关闭与默认右侧位置。
 *
 * @author Joker.X
 */
interface AiFloatingBallStoreDataSource {

    /**
     * 读取悬浮球开关。
     *
     * @return 是否启用悬浮球，未保存时为 false
     */
    suspend fun readEnabled(): Boolean

    /**
     * 保存悬浮球开关。
     *
     * @param enabled 是否启用悬浮球
     */
    suspend fun writeEnabled(enabled: Boolean)

    /**
     * 读取悬浮球停靠位置。
     *
     * @return 停靠位置，缺键时为默认位置
     */
    suspend fun readPosition(): AiFloatingBallPosition

    /**
     * 保存悬浮球停靠位置。
     *
     * @param position 停靠位置
     */
    suspend fun writePosition(position: AiFloatingBallPosition)
}
