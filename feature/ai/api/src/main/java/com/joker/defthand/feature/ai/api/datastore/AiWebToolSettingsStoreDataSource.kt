package com.joker.defthand.feature.ai.api.datastore
import com.joker.defthand.feature.ai.api.repository.AiWebToolSettingsRepository

/**
 * 网页工具设置本地数据源。
 *
 * 接口位于 api 层以便仓库注入；实现类在本模块内绑定，其他模块只通过
 * `AiWebToolSettingsRepository` 访问。存储格式为单键 JSON 文本，内容缺失或损坏时返回 null，
 * 由仓库回落默认设置；写入以 `kotlin.Result` 返回失败，不向调用方抛异常。
 *
 * @author Joker.X
 */
interface AiWebToolSettingsStoreDataSource {

    /**
     * 读取已保存的网页工具设置。
     *
     * @return 已保存设置，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readSettings(): AiWebToolSettings?

    /**
     * 保存网页工具设置。
     *
     * @param settings 网页工具设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeSettings(settings: AiWebToolSettings): Result<Unit>
}
