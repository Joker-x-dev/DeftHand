package com.joker.defthand.feature.ai.api.datastore
import com.joker.defthand.feature.ai.api.repository.AiSkillSettingsRepository

/**
 * 技能设置本地数据源。
 *
 * 接口位于 api 层以便 impl 层注入；实现类在本模块内绑定，外部只通过
 * `AiSkillSettingsRepository` 访问。存储格式为单键 JSON 文本，内容缺失或损坏时返回 null，
 * 由仓库回落默认设置；写入以 `kotlin.Result` 返回失败，不向调用方抛异常。
 *
 * @author Joker.X
 */
interface AiSkillSettingsStoreDataSource {

    /**
     * 读取已保存的技能设置。
     *
     * @return 已保存设置，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readSettings(): AiSkillSettings?

    /**
     * 保存技能设置。
     *
     * @param settings 技能设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeSettings(settings: AiSkillSettings): Result<Unit>
}
