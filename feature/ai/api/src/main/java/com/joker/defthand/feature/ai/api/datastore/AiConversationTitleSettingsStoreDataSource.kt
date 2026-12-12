package com.joker.defthand.feature.ai.api.datastore
import com.joker.defthand.feature.ai.api.repository.AiConversationTitleSettingsRepository

/**
 * 会话标题设置本地数据源。
 *
 * 接口位于 api 层以便 impl 层的仓库实现注入；实现类在本模块内绑定，其他模块只通过
 * `AiConversationTitleSettingsRepository` 访问。存储格式为单键 JSON 文本，内容缺失或损坏时返回 null，
 * 由仓库回落默认设置；写入以 `kotlin.Result` 返回失败，不向调用方抛异常。
 *
 * @author Joker.X
 */
interface AiConversationTitleSettingsStoreDataSource {

    /**
     * 读取已保存的标题设置。
     *
     * @return 已保存设置，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readSettings(): AiConversationTitleSettings?

    /**
     * 保存标题设置。
     *
     * @param settings 标题设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeSettings(settings: AiConversationTitleSettings): Result<Unit>
}
