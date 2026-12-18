package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.agent.toModelConfig
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 子智能体可选模型项。
 *
 * @param id 模型标识：云端为供应商配置标识，端侧为 local: 前缀的端侧模型标识
 * @param providerName 供应商或端侧分组展示名
 * @param modelName 模型展示名
 * @param reasoningEfforts 该模型可选的思考强度，不含跟随模型默认项
 */
internal data class SubagentModelOption(
    val id: String,
    val providerName: String,
    val modelName: String,
    val reasoningEfforts: List<ReasoningEffort>,
)

/**
 * 子智能体模型配置解析。
 *
 * 继承上下文的 fork 始终沿用父模型；干净上下文任务在设置指定独立模型且可解析时路由到该模型，
 * 否则跟随主模型。思考强度先按所选模型能力收敛，再统一沿用父运行的目录与能力约束。
 */
internal object SubagentModelConfigResolver {

    /**
     * 解析子智能体实际运行配置。
     *
     * @param primary 父运行模型配置
     * @param settings 子智能体设置
     * @param forked 是否继承父历史
     * @param secondaryBaseProvider 解析独立模型基础配置，返回 null 表示不可用
     * @return 子智能体运行配置
     */
    fun resolve(
        primary: ModelConfig,
        settings: SubagentSettings,
        forked: Boolean,
        secondaryBaseProvider: (String) -> ModelConfig?,
    ): ModelConfig {
        if (forked) return primary
        val chosenBase = settings.modelId?.takeIf { it.isNotBlank() }?.let(secondaryBaseProvider)
        val base = chosenBase ?: primary
        val explicitEffort = settings.resolvedReasoningEffort
        val effort = when {
            explicitEffort != null -> {
                val capabilities = base.reasoningCapabilities
                when {
                    capabilities != null -> capabilities.normalize(explicitEffort)
                    explicitEffort == ReasoningEffort.OFF -> ReasoningEffort.OFF
                    else -> base.effectiveReasoningEffort
                }
            }

            chosenBase != null -> base.effectiveReasoningEffort
            else -> primary.effectiveReasoningEffort
        }
        return base.copy(
            // 未路由到独立模型时沿用父系统提示，保持请求前缀一致。
            systemPrompt = if (chosenBase == null) primary.systemPrompt else base.systemPrompt,
            terminalTools = primary.terminalTools,
            browserTools = primary.browserTools,
            deviceDirectTools = primary.deviceDirectTools,
            deviceSensitiveReadTools = primary.deviceSensitiveReadTools,
            deviceSensitiveActionTools = primary.deviceSensitiveActionTools,
            subagentTools = primary.subagentTools,
            thinkingEnabled = effort.enablesReasoning,
            reasoningEffort = effort,
            autoCompactionEnabled = primary.autoCompactionEnabled,
        )
    }
}

/**
 * 子智能体模型目录与配置来源。
 *
 * 汇总已启用的云端供应商配置与支持 Agent 能力的端侧模型，供设置页展示与执行器解析；
 * 设置页选择的模型在运行期已被禁用或删除时自动回落到父模型。
 *
 * @param providerConfigRepository 云端供应商配置仓库
 * @param localModelRepository 端侧模型仓库
 * @param localModelConfigStore 端侧推理属性仓库
 * @param agentDefaultsState 智能体默认设置状态
 */
@Singleton
internal class SubagentModelCatalog @Inject constructor(
    private val providerConfigRepository: AiProviderConfigRepository,
    private val localModelRepository: LocalModelRepository,
    private val localModelConfigStore: LocalModelConfigStoreRepository,
    private val agentDefaultsState: AiAgentDefaultsState,
) {

    /**
     * 列出可选的独立模型。
     *
     * @param localGroupLabel 端侧模型分组展示名
     * @return 云端启用配置在前、端侧模型在后
     */
    fun options(localGroupLabel: String): List<SubagentModelOption> = buildList {
        providerConfigRepository.configs.value
            .filter { config -> config.enabled && config.ready }
            .forEach { config -> add(config.toOption()) }
        localModelRepository.models.value
            .filter { model -> model.supportAgent }
            .forEach { model ->
                add(
                    SubagentModelOption(
                        id = LOCAL_PREFIX + model.id,
                        providerName = localGroupLabel,
                        modelName = model.displayName.ifBlank { model.modelId },
                        reasoningEfforts = emptyList(),
                    ),
                )
            }
    }

    /**
     * 读取主对话当前模型展示名。
     *
     * @param uiState 当前 AI 运行参数
     * @return 模型展示名，无法解析时为 null
     */
    fun primaryModelName(uiState: AiSettingsUiState): String? {
        if (uiState.useLocalModel) {
            val model = localModelRepository.models.value.firstOrNull { item -> item.id == uiState.selectedLocalModelId }
                ?: localModelRepository.models.value.firstOrNull()
            return model?.displayName?.ifBlank { model.modelId } ?: uiState.selectedLocalModelId.ifBlank { null }
        }
        val config = providerConfigRepository.config.value
        return config.modelDisplayName.ifBlank { config.model }.ifBlank { null }
    }

    /**
     * 读取当前生效目标的思考强度档位。
     *
     * 已选择且可用的独立模型优先，否则取当前主对话模型；端侧模型没有细分档位。
     *
     * @param uiState 当前 AI 运行参数
     * @param modelId 已选独立模型标识，空表示跟随主模型
     * @return 模型声明的可选思考强度
     */
    fun reasoningEfforts(uiState: AiSettingsUiState, modelId: String?): List<ReasoningEffort> {
        val selected = modelId?.takeIf { it.isNotBlank() }
        if (selected != null) {
            if (selected.startsWith(LOCAL_PREFIX)) return emptyList()
            val config = providerConfigRepository.configs.value.firstOrNull { item ->
                item.configId == selected && item.enabled && item.ready
            }
            if (config != null) return config.reasoningCapabilities?.selectableEfforts.orEmpty()
        }
        if (uiState.useLocalModel) return emptyList()
        val primary = providerConfigRepository.config.value
        return primary.reasoningCapabilities?.selectableEfforts.orEmpty()
    }

    /**
     * 按子智能体设置解析实际运行配置。
     *
     * @param primary 父运行模型配置
     * @param settings 子智能体设置
     * @param forked 是否继承父历史
     * @return 子智能体运行配置
     */
    fun resolve(primary: ModelConfig, settings: SubagentSettings, forked: Boolean): ModelConfig =
        SubagentModelConfigResolver.resolve(primary, settings, forked, ::secondaryBase)

    /**
     * 解析独立模型基础配置。
     *
     * @param modelId 模型标识
     * @return 基础配置，模型不可用时为 null
     */
    private fun secondaryBase(modelId: String): ModelConfig? {
        if (modelId.startsWith(LOCAL_PREFIX)) {
            val localId = modelId.removePrefix(LOCAL_PREFIX)
            val model = localModelRepository.models.value.firstOrNull { item ->
                item.id == localId && item.supportAgent
            } ?: return null
            return buildLocalConfig(model)
        }
        val config = providerConfigRepository.configs.value.firstOrNull { item ->
            item.configId == modelId && item.enabled && item.ready
        } ?: return null
        return config.toModelConfig(defaultSystemPrompt = "")
    }

    /**
     * 构造端侧模型的基础运行配置。
     *
     * @param model 端侧模型
     * @return 基础运行配置
     */
    private fun buildLocalConfig(model: LocalModel): ModelConfig {
        val base = providerConfigRepository.config.value.toModelConfig(defaultSystemPrompt = "")
        val tuning = localModelConfigStore.effective(model, agentDefaultsState.thinkingEnabled.value)
        val supportsThinking = model.supportThinking
        return base.copy(
            providerId = LOCAL_PROVIDER_ID,
            providerName = LOCAL_PROVIDER_NAME,
            providerType = ProviderTypes.LOCAL,
            baseUrl = "",
            apiKey = "",
            model = model.id,
            modelDisplayName = model.displayName.ifBlank { model.modelId },
            contextWindow = tuning.maxNumTokens,
            supportsVision = model.supportVision,
            thinkingEnabled = supportsThinking && tuning.thinkingEnabled,
            reasoningEffort = null,
            reasoningCapabilities = null,
        )
    }

    /**
     * 供应商配置转换为模型选项。
     *
     * @return 模型选项
     */
    private fun AiProviderConfig.toOption(): SubagentModelOption = SubagentModelOption(
        id = configId,
        providerName = providerName.ifBlank { providerId },
        modelName = modelDisplayName.ifBlank { model },
        reasoningEfforts = reasoningCapabilities?.selectableEfforts.orEmpty(),
    )

    private companion object {

        /** 端侧模型标识前缀。 */
        const val LOCAL_PREFIX = "local:"

        /** 端侧 Provider 标识。 */
        const val LOCAL_PROVIDER_ID = "local"

        /** 端侧 Provider 展示名。 */
        const val LOCAL_PROVIDER_NAME = "本地模型"
    }
}
