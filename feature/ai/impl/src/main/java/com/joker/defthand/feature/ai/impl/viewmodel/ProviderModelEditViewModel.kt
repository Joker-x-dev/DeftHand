package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ModelModalities
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ModelSources
import com.joker.defthand.feature.ai.api.model.agent.ProviderModel
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.ProviderModelCatalog
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.isHttpUrl
import com.joker.defthand.feature.ai.impl.state.ProviderModelEditUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 模型编辑页表单草稿。
 *
 * 所有覆写字段留空表示沿用模型元数据；协议与地址覆写只有连接允许时才可编辑并生效。
 *
 * @property modelKey 模型条目标识
 * @property modelId 模型标识
 * @property displayName 显示名称
 * @property contextWindowOverride 上下文窗口覆写文本
 * @property maxOutputTokensOverride 最大输出覆写文本
 * @property reasoningOverride 思考开关覆写：null 继承、false 强制关、true 强制开
 * @property supportsReasoning 模型是否具备思考能力
 * @property reasoningEfforts 支持的思考强度逗号分隔文本
 * @property reasoningDefault 默认强度
 * @property reasoningMandatory 是否强制思考
 * @property reasoningCanDisable 是否可关闭
 * @property reasoningSupportsBudget 是否支持预算
 * @property maxBudgetTokens 预算上限文本
 * @property supportsTools 是否支持工具调用
 * @property supportsVision 是否支持图片输入
 * @property supportsTemperature 是否支持 temperature
 * @property supportsStructuredOutput 是否支持结构化输出
 * @property apiProtocolOverride 协议覆写标识
 * @property baseUrlOverride 地址覆写
 */
internal data class ProviderModelDraft(
    val modelKey: String = "",
    val modelId: String = "",
    val displayName: String = "",
    val contextWindowOverride: String = "",
    val maxOutputTokensOverride: String = "",
    val reasoningOverride: Boolean? = null,
    val supportsReasoning: Boolean = false,
    val reasoningEfforts: Set<ReasoningEffort> = emptySet(),
    val reasoningDefault: ReasoningEffort = ReasoningEffort.DEFAULT,
    val reasoningMandatory: Boolean = false,
    val reasoningCanDisable: Boolean = true,
    val reasoningSupportsBudget: Boolean = false,
    val maxBudgetTokens: String = "",
    val supportsTools: Boolean = false,
    val supportsVision: Boolean = false,
    val supportsTemperature: Boolean? = null,
    val supportsStructuredOutput: Boolean? = null,
    val apiProtocolOverride: String = "",
    val baseUrlOverride: String = "",
) {
    /** 协议覆写解析值，非法或未选择为 null。 */
    val parsedProtocolOverride: ApiProtocol? get() = ApiProtocol.fromWire(apiProtocolOverride)

    companion object {
        /**
         * 由已保存模型构造草稿。
         *
         * @param model 模型条目
         * @return 草稿
         */
        fun fromModel(model: ProviderModel): ProviderModelDraft {
            val capabilities = model.reasoningCapabilitiesOverride ?: model.reasoningCapabilities
            return ProviderModelDraft(
                modelKey = model.modelKey,
                modelId = model.modelId,
                displayName = model.displayName,
                contextWindowOverride = model.contextWindowOverride?.toString().orEmpty(),
                maxOutputTokensOverride = model.maxOutputTokensOverride?.toString().orEmpty(),
                reasoningOverride = model.reasoningOverride,
                supportsReasoning = model.effectiveReasoning == true,
                reasoningEfforts = capabilities?.supportedEfforts?.toSet().orEmpty(),
                reasoningDefault = capabilities?.defaultEffort ?: ReasoningEffort.DEFAULT,
                reasoningMandatory = capabilities?.mandatory == true,
                reasoningCanDisable = capabilities?.canDisable == true,
                reasoningSupportsBudget = capabilities?.supportsBudget == true,
                maxBudgetTokens = capabilities?.maxBudgetTokens?.toString().orEmpty(),
                supportsTools = model.toolCall == true,
                supportsVision = model.supportsVision,
                supportsTemperature = model.supportsTemperature,
                supportsStructuredOutput = model.structuredOutput,
                apiProtocolOverride = model.effectiveApiProtocolOverride?.wireId.orEmpty(),
                baseUrlOverride = model.baseUrlOverride.orEmpty(),
            )
        }

        /**
         * 构造新建自定义模型草稿。
         *
         * @return 空草稿
         */
        fun empty(): ProviderModelDraft = ProviderModelDraft(supportsVision = true, supportsTools = true)
    }
}

/**
 * 模型编辑页 ViewModel。
 *
 * 负责校验模型标识、数值覆写与地址覆写，合并模型元数据后经仓库保存；协议覆写仅对连接允许的协议
 * 生效，不支持的取值在保存时清空。模型能力覆写写入 reasoningCapabilitiesOverride，思考开关覆写写入
 * reasoningOverride，两者互不覆盖。
 *
 * @param navKey 路由参数
 * @param providerConfigRepository 供应商配置仓库
 * @param modelCatalog 官方模型目录
 */
@HiltViewModel(assistedFactory = ProviderModelEditViewModel.Factory::class)
internal class ProviderModelEditViewModel @AssistedInject constructor(
    @Assisted private val navKey: AiRoutes.ProviderModelEdit,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val modelCatalog: ProviderModelCatalog,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ProviderModelEditUiState>(ProviderModelEditUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ProviderModelEditUiState> = _uiState.asStateFlow()

    /** 当前连接配置，供协议覆写能力判断。 */
    val provider: StateFlow<AiProviderConfig?> = providerConfigRepository.configs
        .map { configs -> configs.firstOrNull { it.configId == navKey.configId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 是否允许修改协议覆写。 */
    val supportsProtocolOverride: StateFlow<Boolean> = provider
        .map { it?.supportsModelProtocolOverride == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** 表单草稿可变状态源。 */
    private val _draft = MutableStateFlow(ProviderModelDraft.empty())

    /** 对外暴露的表单草稿。 */
    val draft: StateFlow<ProviderModelDraft> = _draft.asStateFlow()

    /** 字段错误可变状态源。 */
    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())

    /** 对外暴露的字段错误。 */
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()

    /** 保存进行中可变状态源。 */
    private val _isSaving = MutableStateFlow(false)

    /** 对外暴露的保存进行中标记。 */
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    /** 是否新增模型。 */
    val isNewModel: Boolean get() = navKey.modelKey.isEmpty()

    /** 正在编辑的模型条目。 */
    private var original: ProviderModel? = null

    init {
        viewModelScope.launch {
            val config = providerConfigRepository.configs.value.firstOrNull { it.configId == navKey.configId }
            if (config == null) {
                _uiState.value = ProviderModelEditUiState.Error
                return@launch
            }
            if (navKey.modelKey.isEmpty()) {
                _draft.value = ProviderModelDraft.empty()
            } else {
                val stored = config.models.firstOrNull { it.modelKey == navKey.modelKey }
                if (stored == null) {
                    _uiState.value = ProviderModelEditUiState.Error
                    return@launch
                }
                original = stored
                _draft.value = ProviderModelDraft.fromModel(stored).withDefaultReasoningEffort()
            }
            _uiState.value = ProviderModelEditUiState.Success
        }
    }

    /** 更新模型标识。 */
    fun onModelIdChange(value: String) = update { it.copy(modelId = value) }

    /** 更新显示名称。 */
    fun onDisplayNameChange(value: String) = update { it.copy(displayName = value) }

    /** 更新上下文窗口覆写。 */
    fun onContextWindowOverrideChange(value: String) = update { it.copy(contextWindowOverride = value.filter { c -> c.isDigit() }) }

    /** 更新最大输出覆写。 */
    fun onMaxOutputTokensOverrideChange(value: String) = update { it.copy(maxOutputTokensOverride = value.filter { c -> c.isDigit() }) }

    /** 更新思考开关覆写；继承时恢复模型元数据的思考开关。 */
    fun onReasoningOverrideChange(value: Boolean?) = update { it.withReasoningOverride(value, original?.reasoning == true) }

    /** 更新模型是否具备思考能力；显式开关会激活对应的思考覆写。 */
    fun onSupportsReasoningChange(value: Boolean) = update { it.withSupportsReasoning(value) }

    /** 切换某个支持的思考强度；修改能力约束时显式激活思考覆写。 */
    fun onToggleReasoningEffort(effort: ReasoningEffort) = update { draft ->
        val efforts = if (effort in draft.reasoningEfforts) draft.reasoningEfforts - effort else draft.reasoningEfforts + effort
        draft.copy(reasoningEfforts = efforts).activateReasoningOverride()
    }

    /** 更新默认思考强度。 */
    fun onReasoningDefaultChange(effort: ReasoningEffort) = update { it.copy(reasoningDefault = effort).activateReasoningOverride() }

    /** 更新是否强制思考。 */
    fun onReasoningMandatoryChange(value: Boolean) = update { it.copy(reasoningMandatory = value).activateReasoningOverride() }

    /** 更新是否允许关闭思考。 */
    fun onReasoningCanDisableChange(value: Boolean) = update { it.copy(reasoningCanDisable = value).activateReasoningOverride() }

    /** 更新是否支持思考预算。 */
    fun onReasoningBudgetChange(value: Boolean) = update { it.copy(reasoningSupportsBudget = value).activateReasoningOverride() }

    /** 更新思考预算上限。 */
    fun onMaxBudgetTokensChange(value: String) = update { it.copy(maxBudgetTokens = value.filter { c -> c.isDigit() }).activateReasoningOverride() }

    /** 更新工具调用能力。 */
    fun onSupportsToolsChange(value: Boolean) = update { it.copy(supportsTools = value) }

    /** 更新图片输入能力。 */
    fun onSupportsVisionChange(value: Boolean) = update { it.copy(supportsVision = value) }

    /** 更新 temperature 支持能力。 */
    fun onSupportsTemperatureChange(value: Boolean?) = update { it.copy(supportsTemperature = value) }

    /** 更新结构化输出支持能力。 */
    fun onSupportsStructuredOutputChange(value: Boolean?) = update { it.copy(supportsStructuredOutput = value) }

    /** 更新协议覆写。 */
    fun onProtocolOverrideChange(value: String) = update { it.copy(apiProtocolOverride = value) }

    /** 更新 Base URL 覆写。 */
    fun onBaseUrlOverrideChange(value: String) = update { it.copy(baseUrlOverride = value) }

    /** 校验并保存模型；新增时合并官方目录元数据。 */
    fun onSave() {
        if (_isSaving.value) return
        val draft = _draft.value
        val config = provider.value ?: return
        val issues = mutableMapOf<String, String>()
        if (draft.modelId.isBlank()) issues["modelId"] = string(AiImplRes.string.ai_provider_models_err_model_id)
        val contextOverride = parsePositive(draft.contextWindowOverride, "contextWindowOverride", issues)
        val maxOutputOverride = parsePositive(draft.maxOutputTokensOverride, "maxOutputTokensOverride", issues)
        val budget = parsePositive(draft.maxBudgetTokens, "maxBudgetTokens", issues)
        if (draft.baseUrlOverride.isNotBlank() && !draft.baseUrlOverride.isHttpUrl()) {
            issues["baseUrlOverride"] = string(AiImplRes.string.ai_provider_models_err_url)
        }
        if (draft.reasoningSupportsBudget && (budget == null || budget <= 0)) {
            issues["maxBudgetTokens"] = string(AiImplRes.string.ai_provider_models_err_positive)
        }
        if (issues.isNotEmpty()) {
            _errors.value = issues
            return
        }
        val base = original
        val preset = modelCatalog.modelsForProvider(config).firstOrNull { it.modelId.equals(draft.modelId.trim(), ignoreCase = true) }
        val protocolAllowed = config.supportsModelProtocolOverride
        val baseCapabilities = base?.reasoningCapabilities ?: preset?.reasoningCapabilities
        val capabilitiesOverride = draft.toCapabilitiesOverride(budget)
        // 思考开关或能力约束被修改时激活显式覆写，使保存的约束参与实际请求。
        val effectiveReasoningOverride = draft.resolveReasoningOverride(baseCapabilities, budget)
        val sameModelId = base != null && base.modelId.trim().equals(draft.modelId.trim(), ignoreCase = true)
        val model = ProviderModel(
            modelKey = base?.modelKey ?: "model-" + UUID.randomUUID().toString(),
            modelId = draft.modelId.trim(),
            displayName = draft.displayName.trim().ifBlank { preset?.displayName ?: draft.modelId.trim() },
            ownedBy = base?.ownedBy ?: preset?.ownedBy,
            enabled = base?.enabled ?: true,
            isBuiltIn = base?.isBuiltIn ?: false,
            sortOrder = base?.sortOrder ?: ((config.models.maxOfOrNull { it.sortOrder } ?: -1) + 1),
            contextWindow = if (sameModelId) base?.contextWindow ?: preset?.contextWindow else preset?.contextWindow ?: base?.contextWindow,
            contextWindowOverride = contextOverride,
            maxOutputTokens = base?.maxOutputTokens ?: preset?.maxOutputTokens,
            maxOutputTokensOverride = maxOutputOverride,
            inputModalities = if (draft.supportsVision) listOf(ModelModalities.TEXT, ModelModalities.IMAGE) else listOf(ModelModalities.TEXT),
            outputModalities = listOf(ModelModalities.TEXT),
            attachment = draft.supportsVision,
            toolCall = draft.supportsTools,
            reasoning = draft.supportsReasoning,
            reasoningCapabilities = if (sameModelId) base?.reasoningCapabilities ?: preset?.reasoningCapabilities else preset?.reasoningCapabilities,
            reasoningOverride = effectiveReasoningOverride,
            reasoningCapabilitiesOverride = capabilitiesOverride,
            structuredOutput = draft.supportsStructuredOutput,
            supportsTemperature = draft.supportsTemperature,
            reasoningField = base?.reasoningField,
            apiProtocolOverride = if (protocolAllowed) draft.parsedProtocolOverride?.wireId else null,
            baseUrlOverride = if (protocolAllowed) draft.baseUrlOverride.trim().takeIf { it.isNotBlank() } else null,
            customHeaders = base?.customHeaders.orEmpty(),
            customBody = base?.customBody.orEmpty(),
            source = if (base == null) ModelSources.MANUAL else if (base.modelId.trim().equals(draft.modelId.trim(), ignoreCase = true)) base.source else ModelSources.MANUAL,
            createdAt = base?.createdAt ?: System.currentTimeMillis(),
        ).boundTo(config)
        viewModelScope.launch {
            _isSaving.value = true
            providerConfigRepository.saveModel(navKey.configId, model, select = base == null && config.models.isEmpty())
                .onSuccess {
                    AppSnackbar.show(AiImplRes.string.ai_provider_models_saved)
                    navigateBack()
                }
                .onFailure { AppSnackbar.show(it.message ?: string(AiImplRes.string.ai_provider_models_save_failed)) }
            _isSaving.value = false
        }
    }

    /**
     * 解析可选正整数文本。
     *
     * @param raw 输入文本
     * @param key 错误位置
     * @param issues 错误表
     * @return 正整数或 null
     */
    private fun parsePositive(raw: String, key: String, issues: MutableMap<String, String>): Int? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        val value = text.toIntOrNull()?.takeIf { it > 0 }
        if (value == null) issues[key] = string(AiImplRes.string.ai_provider_models_err_positive)
        return value
    }

    /**
     * 更新草稿并清理错误。
     *
     * @param transform 变换
     */
    private inline fun update(transform: (ProviderModelDraft) -> ProviderModelDraft) {
        _draft.value = transform(_draft.value)
        _errors.value = emptyMap()
    }

    /**
     * 解析字符串资源。
     *
     * @param resId 资源 ID
     * @return 文本
     */
    private fun string(@StringRes resId: Int): String = AppRuntimeContext.application.getString(resId)

    /** 模型编辑页 ViewModel 工厂。 */
    @AssistedFactory
    interface Factory {
        /**
         * 创建 ViewModel。
         *
         * @param navKey 路由参数
         * @return ViewModel 实例
         */
        fun create(navKey: AiRoutes.ProviderModelEdit): ProviderModelEditViewModel
    }
}


/**
 * 填充默认思考强度到支持列表。
 *
 * @return 保证默认强度被支持的草稿
 */
internal fun ProviderModelDraft.withDefaultReasoningEffort(): ProviderModelDraft {
    if (!supportsReasoning) return this
    val efforts = if (reasoningDefault != ReasoningEffort.OFF && reasoningDefault != ReasoningEffort.DEFAULT) reasoningEfforts + reasoningDefault else reasoningEfforts
    return copy(reasoningEfforts = efforts)
}

/**
 * 应用思考开关覆写。
 *
 * @param value 覆写值：null 继承，true 强制开启，false 强制关闭
 * @param inheritedReasoning 模型元数据声明的思考开关
 * @return 更新后的草稿
 */
internal fun ProviderModelDraft.withReasoningOverride(value: Boolean?, inheritedReasoning: Boolean): ProviderModelDraft = copy(
    reasoningOverride = value,
    supportsReasoning = value ?: inheritedReasoning,
)

/**
 * 应用显式思考能力开关。
 *
 * @param value 是否具备思考能力
 * @return 更新后的草稿
 */
internal fun ProviderModelDraft.withSupportsReasoning(value: Boolean): ProviderModelDraft = copy(
    supportsReasoning = value,
    reasoningOverride = value,
)

/**
 * 编辑思考能力约束时激活显式覆写，避免修改保留在未生效的继承分支。
 *
 * @return 激活覆写后的草稿
 */
internal fun ProviderModelDraft.activateReasoningOverride(): ProviderModelDraft = if (supportsReasoning) {
    copy(reasoningOverride = true)
} else this

/**
 * 将草稿思考配置折算为模型能力覆写。
 *
 * @param budget 已校验的预算上限
 * @return 支持思考时的能力覆写，关闭思考时为 null
 */
internal fun ProviderModelDraft.toCapabilitiesOverride(budget: Int?): ModelReasoningCapabilities? {
    if (!supportsReasoning) return null
    val efforts = reasoningEfforts.filter { it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT }.distinct().sortedBy { it.ordinal }
    val default = reasoningDefault.takeIf { it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT && it in efforts } ?: ReasoningEffort.DEFAULT
    return ModelReasoningCapabilities(
        supportedEfforts = efforts,
        defaultEffort = default,
        defaultEnabled = true,
        mandatory = reasoningMandatory,
        canDisable = reasoningCanDisable && !reasoningMandatory,
        supportsBudget = reasoningSupportsBudget,
        maxBudgetTokens = budget,
        supportsMaxTokens = null,
    )
}

/**
 * 解析最终保存的思考开关覆写。
 *
 * 显式覆写优先；继承状态下能力约束相对所属模型元数据发生变化时激活显式开启，保证保存的能力约束生效。
 *
 * @param baseCapabilities 所属模型元数据的思考能力
 * @param budget 已校验的预算上限
 * @return 保存的思考开关覆写
 */
internal fun ProviderModelDraft.resolveReasoningOverride(baseCapabilities: ModelReasoningCapabilities?, budget: Int?): Boolean? = when {
    reasoningOverride != null -> reasoningOverride
    supportsReasoning -> {
        val built = toCapabilitiesOverride(budget)
        if (built != null && baseCapabilities != null && built.sameEditableConstraints(baseCapabilities)) null else true
    }
    else -> null
}

/**
 * 比较两份思考能力约束的界面可编辑字段，忽略元数据独有的默认开关与最大输出标记。
 *
 * @param other 另一份能力约束
 * @return 可编辑字段全部一致时为 true
 */
private fun ModelReasoningCapabilities.sameEditableConstraints(other: ModelReasoningCapabilities): Boolean {
    val ownEfforts = supportedEfforts.filter { it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT }.toSet()
    val otherEfforts = other.supportedEfforts.filter { it != ReasoningEffort.OFF && it != ReasoningEffort.DEFAULT }.toSet()
    return ownEfforts == otherEfforts &&
        (defaultEffort ?: ReasoningEffort.DEFAULT) == (other.defaultEffort ?: ReasoningEffort.DEFAULT) &&
        mandatory == other.mandatory &&
        canDisable == other.canDisable &&
        supportsBudget == other.supportsBudget &&
        (if (supportsBudget) maxBudgetTokens else null) == (if (other.supportsBudget) other.maxBudgetTokens else null)
}
