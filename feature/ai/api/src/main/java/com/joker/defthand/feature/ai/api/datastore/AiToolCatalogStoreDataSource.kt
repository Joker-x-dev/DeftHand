package com.joker.defthand.feature.ai.api.datastore
import com.joker.defthand.feature.ai.api.repository.AiToolCatalogSettingsRepository

/**
 * 工具目录设置本地数据源。
 *
 * 接口位于 api 层以便 impl 层的仓库实现注入；实现类在本模块内绑定，其他模块只通过
 * `AiToolCatalogSettingsRepository` 访问。存储格式为单键 JSON 文本，内容缺失时返回 null，损坏时报告读取失败，
 * 由仓库回落默认设置；写入以 `kotlin.Result` 返回失败，不向调用方抛异常。
 *
 * @author Joker.X
 */
interface AiToolCatalogStoreDataSource {

    /**
     * 读取已保存的工具目录设置。
     *
     * @return 已保存设置，未保存时为 null
     * @author Joker.X
     */
    suspend fun readSettings(): AiToolCatalogSettings?

    /**
     * 保存工具目录设置。
     *
     * @param settings 工具目录设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeSettings(settings: AiToolCatalogSettings): Result<Unit>
}
