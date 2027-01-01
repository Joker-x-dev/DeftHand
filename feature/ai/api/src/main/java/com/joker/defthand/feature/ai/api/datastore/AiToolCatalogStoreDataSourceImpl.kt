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

    /** 仅首次使用允许默认值，已有数据损坏时不得静默恢复已关闭的工具。 */
    override suspend fun readSettings(): AiToolCatalogSettings? {
        val raw = MMKVUtils.getString(KEY_TOOL_CATALOG_SETTINGS, "")
        if (raw.isNullOrBlank()) return null
        return checkNotNull(AiToolCatalogSettingsCodec.decodeOrNull(raw)) { "工具设置无法解析" }
    }

    /**
     * 写入并回读验证，避免存储拒绝写入时误报成功。
     * @param settings 本次工具开关
     * @return 存储结果
     */
    override suspend fun writeSettings(settings: AiToolCatalogSettings): Result<Unit> = runCatching {
        val encoded = AiToolCatalogSettingsCodec.encode(settings)
        MMKVUtils.putString(KEY_TOOL_CATALOG_SETTINGS, encoded)
        check(MMKVUtils.getString(KEY_TOOL_CATALOG_SETTINGS, "") == encoded) { "工具设置未能写入" }
    }
}
