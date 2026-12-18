package com.joker.defthand.feature.ai.impl.state

/**
 * 供应商模型管理页页面阶段。
 *
 * 只表达读取连接配置的加载过程，不承载模型列表、搜索文本或导入候选等业务数据。
 */
internal sealed interface ProviderModelsUiState {
    /** 读取连接配置中。 */
    data object Loading : ProviderModelsUiState
    /** 已就绪。 */
    data object Success : ProviderModelsUiState
    /** 连接不存在或读取失败。 */
    data object Error : ProviderModelsUiState
}
