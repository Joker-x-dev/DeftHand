package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的网页工具设置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [AiWebToolSettingsCodec]；读取后收敛数值区间，
 * 非法或空白内容不会进入运行期。搜索凭据与其他设置同键保存，不写入日志。
 *
 * @author Joker.X
 */
internal class AiWebToolSettingsStoreDataSourceImpl @Inject constructor() : AiWebToolSettingsStoreDataSource {

    private companion object {

        /** 网页工具设置存储键。 */
        const val KEY_WEB_TOOL_SETTINGS = "ai_web_tool_settings"
    }

    override suspend fun readSettings(): AiWebToolSettings? =
        AiWebToolSettingsCodec.decodeOrNull(
            MMKVUtils.getString(KEY_WEB_TOOL_SETTINGS, ""),
        )

    override suspend fun writeSettings(settings: AiWebToolSettings): Result<Unit> =
        runCatching {
            MMKVUtils.putString(
                KEY_WEB_TOOL_SETTINGS,
                AiWebToolSettingsCodec.encode(settings),
            )
        }
}
