package com.joker.defthand.feature.ai.api.datastore
import com.joker.defthand.feature.ai.api.repository.AiSpeechSettingsRepository

/**
 * 语音设置本地数据源。
 *
 * 接口位于 api 层以便仓库注入；实现类在本模块内绑定，其他模块只通过
 * `AiSpeechSettingsRepository` 访问。存储格式为单键 JSON 文本，内容缺失或损坏时返回 null，
 * 由仓库回落默认设置；写入以 `kotlin.Result` 返回失败，不向调用方抛异常。
 *
 * @author Joker.X
 */
interface AiSpeechSettingsStoreDataSource {

    /**
     * 读取已保存的语音设置。
     *
     * @return 已保存设置，未保存或内容损坏时为 null
     * @author Joker.X
     */
    suspend fun readSettings(): AiSpeechSettings?

    /**
     * 保存语音设置。
     *
     * @param settings 语音设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun writeSettings(settings: AiSpeechSettings): Result<Unit>
}
