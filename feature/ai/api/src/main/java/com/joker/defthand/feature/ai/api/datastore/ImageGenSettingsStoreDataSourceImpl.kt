package com.joker.defthand.feature.ai.api.datastore

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject

/**
 * 基于 MMKV 的 AI 生图设置数据源。
 *
 * 设置仅包含普通明文选项，凭据不写入该存储。
 *
 * @author Joker.X
 */
internal class ImageGenSettingsStoreDataSourceImpl @Inject constructor() : ImageGenSettingsStoreDataSource {

    override suspend fun readSettings(): ImageGenSettings? = ImageGenSettingsCodec.decodeOrNull(
        MMKVUtils.getString(KEY_IMAGE_GEN_SETTINGS, ""),
    )

    override suspend fun writeSettings(settings: ImageGenSettings): Result<Unit> = runCatching {
        MMKVUtils.putString(KEY_IMAGE_GEN_SETTINGS, ImageGenSettingsCodec.encode(settings))
    }

    /** 存储键。 */
    private companion object {
        const val KEY_IMAGE_GEN_SETTINGS = "ai_image_gen_settings"
    }
}
