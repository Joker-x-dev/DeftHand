package com.joker.defthand.feature.ai.api.datastore

/**
 * AI 生图设置本地数据源。
 *
 * 接口位于 api 层以便 impl 层仓库注入，实现类在本模块内绑定；其他模块只通过
 * `ImageGenSettingsRepository` 访问。存储内容为单键 JSON 文本，缺失或损坏时返回 null。
 *
 * @author Joker.X
 */
interface ImageGenSettingsStoreDataSource {

    /**
     * 读取已保存的生图设置。
     *
     * @return 已保存设置，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readSettings(): ImageGenSettings?

    /**
     * 保存生图设置。
     *
     * @param settings 生图设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeSettings(settings: ImageGenSettings): Result<Unit>
}
