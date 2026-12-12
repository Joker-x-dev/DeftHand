package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的技能设置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [AiSkillSettingsCodec]；读取后收敛设置，
 * 保证空白与重复技能标识不会进入运行期判断。
 *
 * @author Joker.X
 */
internal class AiSkillSettingsStoreDataSourceImpl @Inject constructor() : AiSkillSettingsStoreDataSource {

    private companion object {

        /** 技能设置存储键。 */
        const val KEY_SKILL_SETTINGS = "ai_skill_settings"
    }

    override suspend fun readSettings(): AiSkillSettings? =
        AiSkillSettingsCodec.decodeOrNull(
            MMKVUtils.getString(KEY_SKILL_SETTINGS, ""),
        )

    override suspend fun writeSettings(settings: AiSkillSettings): Result<Unit> = runCatching {
        MMKVUtils.putString(
            KEY_SKILL_SETTINGS,
            AiSkillSettingsCodec.encode(settings),
        )
    }
}
