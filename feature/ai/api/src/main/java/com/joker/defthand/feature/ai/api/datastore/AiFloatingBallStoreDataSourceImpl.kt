package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition
import com.joker.defthand.feature.ai.api.model.AiFloatingBallSide
import javax.inject.Inject

/**
 * 基于 MMKV 的悬浮球开关与停靠位置数据源。
 *
 * 键名不随界面文案变化；读取时对枚举名和比例做容错，损坏值回退默认值。
 *
 * @author Joker.X
 */
internal class AiFloatingBallStoreDataSourceImpl @Inject constructor() : AiFloatingBallStoreDataSource {

    private companion object {
        /** MMKV 键名：悬浮球开关。 */
        const val KEY_ENABLED = "ai_floating_ball_enabled"

        /** MMKV 键名：停靠边缘。 */
        const val KEY_SIDE = "ai_floating_ball_side"

        /** MMKV 键名：竖直比例。 */
        const val KEY_VERTICAL_FRACTION = "ai_floating_ball_vertical_fraction"
    }

    override suspend fun readEnabled(): Boolean = MMKVUtils.getBoolean(KEY_ENABLED, false)

    override suspend fun writeEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_ENABLED, enabled)
    }

    override suspend fun readPosition(): AiFloatingBallPosition {
        val defaults = AiFloatingBallPosition()
        val side = AiFloatingBallSide.entries.firstOrNull {
            it.name == MMKVUtils.getString(KEY_SIDE, defaults.side.name)
        } ?: defaults.side
        val fraction = MMKVUtils.getFloat(KEY_VERTICAL_FRACTION, defaults.verticalFraction)
        return AiFloatingBallPosition(side = side, verticalFraction = fraction).normalized()
    }

    override suspend fun writePosition(position: AiFloatingBallPosition) {
        val normalized = position.normalized()
        MMKVUtils.putString(KEY_SIDE, normalized.side.name)
        MMKVUtils.putFloat(KEY_VERTICAL_FRACTION, normalized.verticalFraction)
    }
}
