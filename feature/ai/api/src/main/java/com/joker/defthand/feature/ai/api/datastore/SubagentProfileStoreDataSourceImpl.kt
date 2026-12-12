package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfileEntries
import javax.inject.Inject

/**
 * 基于 MMKV 的子代理档案数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [SubagentProfileCodec]；写入前收敛取值，读取后同样收敛，
 * 保证不完整条目与重复名称不会进入档案目录。
 *
 * @author Joker.X
 */
internal class SubagentProfileStoreDataSourceImpl @Inject constructor() : SubagentProfileStoreDataSource {

    private companion object {

        /** 子代理档案存储键。 */
        const val KEY_SUBAGENT_PROFILES = "ai_subagent_profiles"
    }

    override suspend fun readEntries(): SubagentProfileEntries? =
        SubagentProfileCodec.decodeOrNull(MMKVUtils.getString(KEY_SUBAGENT_PROFILES, ""))

    override suspend fun writeEntries(entries: SubagentProfileEntries): Result<Unit> = runCatching {
        // 只写入收敛后的集合，避免重复名称与不完整档案落库。
        MMKVUtils.putString(KEY_SUBAGENT_PROFILES, SubagentProfileCodec.encode(entries))
    }

    override suspend fun clearEntries(): Result<Unit> = runCatching {
        MMKVUtils.remove(KEY_SUBAGENT_PROFILES)
    }
}
