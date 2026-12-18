package com.joker.defthand.feature.ai.impl.state

/**
 * 模型编辑页页面阶段。
 */
internal sealed interface ProviderModelEditUiState {
    /** 读取连接与模型条目中。 */
    data object Loading : ProviderModelEditUiState
    /** 草稿已就绪。 */
    data object Success : ProviderModelEditUiState
    /** 连接或模型不存在。 */
    data object Error : ProviderModelEditUiState
}
