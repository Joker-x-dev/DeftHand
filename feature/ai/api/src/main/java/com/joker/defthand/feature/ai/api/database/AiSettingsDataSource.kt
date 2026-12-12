package com.joker.defthand.feature.ai.api.database

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState

/**
 * AI 模式运行参数本地数据源契约。
 *
 * 与网络、键值存储、文件存储数据源写法一致：接口对外提供能力，实现由 Hilt 绑定，
 * 其他模块统一通过仓库取用数据。
 *
 * @author Joker.X
 */
interface AiSettingsDataSource {

    /**
     * 读取 AI 设置。
     *
     * @return 已保存的设置，未保存时为 null
     * @author Joker.X
     */
    suspend fun load(): AiSettingsUiState?

    /**
     * 保存 AI 设置。
     *
     * @param state AI 设置
     * @author Joker.X
     */
    suspend fun save(state: AiSettingsUiState)
}
