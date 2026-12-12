package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的工具目录设置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [AiToolCatalogSettingsCodec]；读取后收敛设置，
 * 保证空白与重复工具名不会进入运行期目录。
 *
 * @author Joker.X
 */
internal class AiToolCatalogStoreDataSourceImpl @Inject constructor() : AiToolCatalogStoreDataSource {

    private companion object {

        /** 工具目录设置存储键。 */
        const val KEY_TOOL_CATALOG_SETTINGS = "ai_tool_catalog_settings"
    }

    override suspend fun readSettings(): AiToolCatalogSettings? =
        AiToolCatalogSettingsCodec.decodeOrNull(
            MMKVUtils.getString(KEY_TOOL_CATALOG_SETTINGS, ""),
        )

    override suspend fun writeSettings(settings: AiToolCatalogSettings): Result<Unit> = runCatching {
        MMKVUtils.putString(
            KEY_TOOL_CATALOG_SETTINGS,
            AiToolCatalogSettingsCodec.encode(settings),
        )
    }
}
