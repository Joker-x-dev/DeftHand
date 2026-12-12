package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfigEntries
import javax.inject.Inject

/**
 * 基于 MMKV 的模型供应商配置数据源。
 *
 * 存储键固定为单键 JSON，读写统一经过 [AiProviderConfigCodec]；写入前收敛取值，读取后同样收敛，
 * 保证非法枚举字符串与悬空选中项不会进入 Provider 请求。存储键沿用旧版本的键名，旧内容解码为
 * 空集合，首次保存即覆盖为集合格式。
 *
 * @author Joker.X
 */
internal class AiProviderConfigStoreDataSourceImpl @Inject constructor() : AiProviderConfigStoreDataSource {

    private companion object {

        /** 供应商配置存储键。 */
        const val KEY_PROVIDER_CONFIG = "ai_provider_config"
    }

    override suspend fun readEntries(): AiProviderConfigEntries? =
        AiProviderConfigCodec.decodeOrNull(MMKVUtils.getString(KEY_PROVIDER_CONFIG, ""))

    override suspend fun writeEntries(entries: AiProviderConfigEntries): Result<Unit> = runCatching {
        // 只写入收敛后的集合，避免非法取值与悬空选中项落库。
        MMKVUtils.putString(KEY_PROVIDER_CONFIG, AiProviderConfigCodec.encode(entries))
    }

    override suspend fun clearEntries(): Result<Unit> = runCatching {
        MMKVUtils.remove(KEY_PROVIDER_CONFIG)
    }
}
