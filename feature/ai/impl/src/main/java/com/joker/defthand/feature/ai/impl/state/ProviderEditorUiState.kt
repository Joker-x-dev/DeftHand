package com.joker.defthand.feature.ai.impl.state
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderEditorViewModel

/**
 * 供应商表单页页面阶段。
 *
 * 只表达读取待编辑配置的加载过程与结果，不承载表单草稿、校验提示、保存状态等业务数据；
 * 业务数据由 `ProviderEditorViewModel` 的独立状态流提供。
 *
 * @author Joker.X
 */
internal sealed interface ProviderEditorUiState {

    /** 表单草稿准备中。 */
    data object Loading : ProviderEditorUiState

    /** 草稿已就绪，可编辑并保存。 */
    data object Success : ProviderEditorUiState

    /** 待编辑的配置已不存在，无法继续编辑。 */
    data object Error : ProviderEditorUiState
}
