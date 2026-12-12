package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.feature.ai.api.model.AiIslandCameraPosition
import com.joker.defthand.feature.ai.api.model.AiIslandConfig
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import jakarta.inject.Inject

/**
 * 基于 MMKV 的 AI 灵动岛外观数据源。
 *
 * 键名沿用历史实现，保证升级后用户已调整的外观不丢失。
 *
 * @author Joker.X
 */
class AiIslandStoreDataSourceImpl @Inject constructor() : AiIslandStoreDataSource {

    private companion object {
        const val KEY_CAMERA = "ai_island_camera"
        const val KEY_OFFSET_X = "ai_island_offset_x"
        const val KEY_OFFSET_Y = "ai_island_offset_y"
        const val KEY_WIDTH = "ai_island_width"
        const val KEY_CAMERA_GAP = "ai_island_camera_gap"
        const val KEY_HEIGHT = "ai_island_height"
        const val KEY_CORNER = "ai_island_corner"
    }

    override suspend fun readConfig(): AiIslandConfig {
        val defaults = AiIslandConfig()
        return AiIslandConfig(
            // 持久化的是枚举序号，越界时回退默认位置而不是抛异常。
            cameraPosition = AiIslandCameraPosition.entries
                .getOrElse(MMKVUtils.getInt(KEY_CAMERA, defaults.cameraPosition.ordinal)) {
                    defaults.cameraPosition
                },
            offsetXDp = MMKVUtils.getInt(KEY_OFFSET_X, defaults.offsetXDp),
            offsetYDp = MMKVUtils.getInt(KEY_OFFSET_Y, defaults.offsetYDp),
            widthDp = MMKVUtils.getInt(KEY_WIDTH, defaults.widthDp),
            cameraGapDp = MMKVUtils.getInt(KEY_CAMERA_GAP, defaults.cameraGapDp),
            heightDp = MMKVUtils.getInt(KEY_HEIGHT, defaults.heightDp),
            cornerDp = MMKVUtils.getInt(KEY_CORNER, defaults.cornerDp),
        )
    }

    override suspend fun writeConfig(config: AiIslandConfig) {
        MMKVUtils.putInt(KEY_CAMERA, config.cameraPosition.ordinal)
        MMKVUtils.putInt(KEY_OFFSET_X, config.offsetXDp)
        MMKVUtils.putInt(KEY_OFFSET_Y, config.offsetYDp)
        MMKVUtils.putInt(KEY_WIDTH, config.widthDp)
        MMKVUtils.putInt(KEY_CAMERA_GAP, config.cameraGapDp)
        MMKVUtils.putInt(KEY_HEIGHT, config.heightDp)
        MMKVUtils.putInt(KEY_CORNER, config.cornerDp)
    }
}
