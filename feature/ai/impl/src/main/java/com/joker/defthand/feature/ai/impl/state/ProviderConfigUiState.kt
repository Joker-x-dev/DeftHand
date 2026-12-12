package com.joker.defthand.feature.ai.impl.state
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderConfigViewModel

/**
 * 供应商配置页页面阶段。
 *
 * 只表达读取已保存配置时的加载过程与是否已有配置，不承载配置列表、当前选中项、表单输入、开关
 * 状态等业务数据；业务数据由 `ProviderConfigViewModel` 的独立状态流提供。
 *
 * @author Joker.X
 */
internal sealed interface ProviderConfigUiState {

    /** 配置读取中。 */
    data object Loading : ProviderConfigUiState

    /** 配置已就绪，可编辑并保存。 */
    data object Success : ProviderConfigUiState

    /** 配置读取失败，可重试。 */
    data object Error : ProviderConfigUiState

    /** 尚未配置任何供应商，需要通过选择弹层新增。 */
    data object Empty : ProviderConfigUiState
}
