package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.view.LocalModelTuneSheetRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 端侧模型性能调节弹层 ViewModel。
 *
 * 承载单个模型的推理属性（后端、上下文长度、Top-K、Top-P、温度、投机解码）编辑与保存；
 * 表单按模型能力对齐 Google AI Edge Gallery：仅在已知上下文长度时可调记忆长度，
 * 仅在模型支持时显示投机解码开关。
 *
 * @param configStore 端侧模型个性化设置仓库
 * @author Joker.X
 */
@HiltViewModel
class LocalModelTuneSheetViewModel @Inject constructor(
    private val configStore: LocalModelConfigStoreRepository,
    private val agentDefaultsState: AiAgentDefaultsState,
) : BaseViewModel() {

    /** 当前编辑的模型标识。 */
    private var modelId: String = ""

    /** 正在编辑的推理属性。 */
    private val _config = MutableStateFlow(LocalModelConfig())
    val config: StateFlow<LocalModelConfig> = _config.asStateFlow()

    /** 可选加速器（来自模型声明的兼容加速器），为空时回退 GPU/CPU。 */
    private val _acceleratorOptions = MutableStateFlow(listOf(ModelBackend.GPU, ModelBackend.CPU))
    val acceleratorOptions: StateFlow<List<ModelBackend>> = _acceleratorOptions.asStateFlow()

    /** 记忆长度可调范围；为 null 表示模型未声明上下文长度，只读展示。 */
    private val _maxTokensRange = MutableStateFlow<IntRange?>(null)
    val maxTokensRange: StateFlow<IntRange?> = _maxTokensRange.asStateFlow()

    /** 是否显示投机解码开关（仅模型声明支持时）。 */
    private val _showSpeculative = MutableStateFlow(false)
    val showSpeculative: StateFlow<Boolean> = _showSpeculative.asStateFlow()

    /** 是否显示思考预算（仅模型声明 llm_thinking 时）。 */
    private val _showThinkingBudget = MutableStateFlow(false)
    val showThinkingBudget: StateFlow<Boolean> = _showThinkingBudget.asStateFlow()

    /** 模型是否声明 Agent 能力，用于提示上下文需求。 */
    private val _showAgent = MutableStateFlow(false)
    val showAgent: StateFlow<Boolean> = _showAgent.asStateFlow()

    /**
     * 打开性能调节弹层。
     *
     * @param model 目标端侧模型
     * @author Joker.X
     */
    fun onOpenSheet(model: LocalModel) {
        modelId = model.id
        // 打开时用实际生效值（用户覆盖 or 后端/导入默认）。
        _config.value = configStore.effective(model, agentDefaultsState.thinkingEnabled.value)
        _acceleratorOptions.value = model.accelerators
            .mapNotNull { label ->
                when (label.trim().lowercase()) {
                    "gpu" -> ModelBackend.GPU
                    "cpu" -> ModelBackend.CPU
                    else -> null
                }
            }
            .ifEmpty { listOf(ModelBackend.GPU, ModelBackend.CPU) }
        // 仅在模型声明了上下文长度时开放记忆长度滑块（对齐 Gallery）。
        _maxTokensRange.value = model.maxContextLength
            .takeIf { it > 0 }
            ?.let { minOf(2000, it)..it }
        _showSpeculative.value = model.speculativeDecoding
        // 仅支持图片的模型才提供识别模式选择。
        // 仅声明思考能力的模型才提供思考预算；开关统一在 AI 设置页。
        _showThinkingBudget.value = model.supportThinking
        // Agent 模型需要更大的上下文承载工具声明。
        _showAgent.value = model.supportAgent
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(AiRes.string.ai_model_tune),
            options = AppSheetOptions(
                // 标题栏左右为关闭 / 保存。
                startAction = {
                    AppIconButton(
                        onClick = { onClose() },
                        modifier = Modifier.padding(start = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_x),
                            contentDescription = AppBottomSheetState.resolveString(AiRes.string.ai_action_cancel),
                        )
                    }
                },
                endAction = {
                    AppIconButton(
                        onClick = { onSave() },
                        modifier = Modifier.padding(end = SpaceHorizontalMedium),
                    ) {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_check),
                            contentDescription = AppBottomSheetState.resolveString(AiRes.string.ai_action_save),
                        )
                    }
                },
                // 与其它表单弹层统一：去掉弹层默认内外边距，留白交给内容控制。
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
            ),
            content = { LocalModelTuneSheetRoute(viewModel = this) },
        )
    }

    /**
     * 切换推理后端。
     *
     * @param index 加速器选项索引
     * @author Joker.X
     */
    fun onBackendChange(index: Int) {
        val backend = _acceleratorOptions.value.getOrElse(index) { ModelBackend.GPU }
        _config.update { it.copy(backend = backend) }
    }

    /**
     * 更新上下文长度。
     *
     * @param value 上下文长度
     * @author Joker.X
     */
    fun onMaxTokensChange(value: Float) {
        _config.update { it.copy(maxNumTokens = value.roundToInt()) }
    }

    /**
     * 更新 Top-K。
     *
     * @param value Top-K
     * @author Joker.X
     */
    fun onTopKChange(value: Float) {
        _config.update { it.copy(topK = value.roundToInt()) }
    }

    /**
     * 更新 Top-P。
     *
     * @param value Top-P
     * @author Joker.X
     */
    fun onTopPChange(value: Float) {
        _config.update { it.copy(topP = value) }
    }

    /**
     * 更新采样温度。
     *
     * @param value 温度
     * @author Joker.X
     */
    fun onTemperatureChange(value: Float) {
        _config.update { it.copy(temperature = value) }
    }

    /**
     * 更新是否启用投机解码。
     *
     * @param value 是否启用
     * @author Joker.X
     */
    fun onSpeculativeChange(value: Boolean) {
        _config.update { it.copy(enableSpeculativeDecoding = value) }
    }

    /**
     * 更新思考预算。
     *
     * @param value 思考预算（token）
     * @author Joker.X
     */
    fun onThinkingBudgetChange(value: Float) {
        _config.update { it.copy(thinkingBudget = value.roundToInt().coerceAtLeast(1)) }
    }

    /**
     * 更新识别模式。
     *
     * @param value 识别模式
     * @author Joker.X
     */
    /**
     * 保存配置并关闭弹层。
     *
     * @author Joker.X
     */
    fun onSave() {
        viewModelScope.launch { configStore.save(modelId, _config.value) }
        onClose()
    }

    /**
     * 关闭弹层。
     *
     * @author Joker.X
     */
    fun onClose() = AppBottomSheetState.hide()
}
