package com.joker.defthand.feature.ai.impl.runtime.scheduler

import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.R as AiApiRes
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AiProviderConfig
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.toModelConfig
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTexts
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentToolApprovalPolicy
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentMemoryPromptSection
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptExtensions
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentSkillPromptSection
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentMemoryRepository
import com.joker.defthand.feature.ai.impl.runtime.browser.BrowserRunSession
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillRegistry
import com.joker.defthand.feature.ai.impl.state.AiAgentDefaultsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import com.joker.defthand.feature.ai.impl.state.AiToolCatalogState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 定时任务的模型执行实现。
 *
 * 解析并裁剪运行所用的模型配置、思考强度与工具目录，通过 Agent 运行事件流完成单次无人值守执行。
 * 任务能力只与全局开关取交集，不放大权限；运行期间只保留任务自用的记事本与交付上报工具。
 * 模型等待与失败收敛为结果对象，由运行编排层统一推进状态、归档与通知。
 */
@Singleton
internal class ScheduledTaskAgentEngine @Inject constructor(
    private val runStream: AgentRunStream,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val localModelRepository: LocalModelRepository,
    private val localModelConfigStore: LocalModelConfigStoreRepository,
    private val settingsState: AiSettingsState,
    private val agentDefaultsState: AiAgentDefaultsState,
    private val capabilityState: AgentCapabilitySource,
    private val aiToolCatalogState: dagger.Lazy<AiToolCatalogState>,
    private val toolCatalog: DefaultAgentToolCatalog,
    private val memoryRepository: AgentMemoryRepository,
    private val skillRegistry: SkillRegistry,
    private val toolExecutor: dagger.Lazy<com.joker.defthand.feature.ai.api.model.agent.ToolExecutor>,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ScheduledTaskEngine {

    override suspend fun run(
        task: ScheduledTask,
        context: ScheduledTaskRunContext,
        history: List<ConversationMessage>,
        control: ScheduledTaskRunControl,
    ): ScheduledTaskEngineOutcome {
        val texts = ScheduledTaskTexts.default()
        val resolved = resolveModel(task)
        if (!isUsable(resolved.config)) {
            return ScheduledTaskEngineOutcome(
                status = ScheduledTaskEngineStatus.FAILED,
                message = texts.get(AiApiRes.string.ai_scheduled_error_no_model_configured),
                modelLabel = resolved.label,
            )
        }
        if (aiToolCatalogState.get().load().isFailure) {
            return ScheduledTaskEngineOutcome(
                status = ScheduledTaskEngineStatus.FAILED,
                message = texts.get(AiApiRes.string.api_tool_settings_unavailable),
                modelLabel = resolved.label,
            )
        }
        val base = resolved.config
        val trimmed = trimConfig(base, task)
        val withGuidance = trimmed.copy(
            systemPrompt = listOf(trimmed.systemPrompt, context.buildSystemGuidance())
                .filter { it.isNotBlank() }
                .joinToString("\n\n"),
        )
        val configured = ScheduledTaskTaskPolicy.applyReasoningOverride(withGuidance, task)
        val capabilities = capabilityState.snapshot().copy(visionAvailable = base.supportsVision)
        val options = ScheduledTaskTaskPolicy.trimCatalogOptions(trimmedOptions(base), task)
        val allowedNames = toolCatalog
            .descriptors(capabilities, options)
            .filter { descriptor -> descriptor.enabled }
            .map { descriptor -> descriptor.name }
            .toSet()
        val delegate = toolExecutor.get()
        val guardedExecutor = com.joker.defthand.feature.ai.api.model.agent.ToolExecutor { call ->
            if (call.name in allowedNames && aiToolCatalogState.get().isEnabled(call.name)) {
                delegate.execute(call)
            } else {
                rejectedToolResult(call.name)
            }
        }
        val sessionKey = "scheduled-" + context.runId
        BrowserRunSession.begin(sessionKey)
        var finalContent = ""
        var failureMessage = ""
        var cancelled = false
        try {
            val request = AgentRunRequest(
                config = configured,
                prompt = task.prompt,
                history = history,
                capabilities = capabilities,
                toolExecutor = guardedExecutor,
                runControl = control,
                catalogOptions = options,
                approvalPolicy = AgentToolApprovalPolicy.NO_APPROVAL,
                operationId = context.runId,
                sessionId = sessionKey,
                taskVerifyEnabled = false,
                recordScreenshots = false,
                extensions = AgentPromptExtensions(
                    memory = AgentMemoryPromptSection(memoryRepository, base.contextWindow),
                    skill = AgentSkillPromptSection(skillRegistry),
                ),
                onCompleted = { response -> finalContent = response.content },
            )
            runStream.run(request).catch { failure ->
                AppLogger.e("定时任务模型运行事件流异常", failure)
                failureMessage = failure.message?.takeIf { it.isNotBlank() } ?: failure.javaClass.simpleName
            }.collect { event ->
                when (event) {
                    is AgentEvent.RunFailed -> {
                        failureMessage = event.message.takeIf { it.isNotBlank() } ?: event.code
                    }
                    is AgentEvent.Cancelled -> cancelled = true
                    else -> Unit
                }
            }
        } catch (cancel: CancellationException) {
            // 取消信号属于结构化并发控制，记录取消后继续向调用方传播
            control.cancel()
            throw cancel
        } catch (failure: Throwable) {
            AppLogger.e("定时任务模型运行失败", failure)
            failureMessage = failure.message?.takeIf { it.isNotBlank() } ?: failure.javaClass.simpleName
        } finally {
            BrowserRunSession.end()
        }
        val label = resolved.label
        return when {
            cancelled || control.isCancelled -> ScheduledTaskEngineOutcome(
                status = ScheduledTaskEngineStatus.CANCELLED,
                message = texts.get(AiApiRes.string.ai_scheduled_run_cancelled_summary),
                modelLabel = label,
            )
            failureMessage.isNotBlank() -> ScheduledTaskEngineOutcome(
                status = ScheduledTaskEngineStatus.FAILED,
                message = failureMessage.take(MAX_ERROR_CHARS),
                modelLabel = label,
            )
            else -> ScheduledTaskEngineOutcome(
                status = ScheduledTaskEngineStatus.COMPLETED,
                content = finalContent,
                modelLabel = label,
            )
        }
    }

    /** 模型解析结果：运行配置与展示标签。 */
    private data class ResolvedModel(val config: ModelConfig, val label: String)

    /**
     * 解析任务使用的模型。
     *
     * 任务显式指定的模型标识先匹配云端配置实例与端侧模型标识；匹配不到时回落到全局默认模型。
     * 全局启用端侧模式时优先使用已选端侧模型，否则使用当前云端配置，不可用时再回落。
     */
    private fun resolveModel(task: ScheduledTask): ResolvedModel {
        val override = task.modelId?.takeIf { it.isNotBlank() }
        if (override != null) {
            val cloud = providerConfigRepository.configs.value.firstOrNull { it.configId == override }
            if (cloud != null && cloud.enabled && cloud.ready) {
                return ResolvedModel(cloud.toModelConfig(defaultSystemPrompt = ""), modelLabel(cloud))
            }
            val local = localModelRepository.find(override)
            if (local != null && local.supportAgent) {
                return ResolvedModel(localConfig(local.id), localLabel(local.displayName, local.id))
            }
        }
        val settings = settingsState.uiState.value
        if (settings.useLocalModel) {
            localModelRepository.find(settings.selectedLocalModelId)?.let { local ->
                if (local.supportAgent) {
                    return ResolvedModel(localConfig(local.id), localLabel(local.displayName, local.id))
                }
            }
        }
        val cloud = providerConfigRepository.config.value
        if (cloud.ready) {
            return ResolvedModel(cloud.toModelConfig(defaultSystemPrompt = ""), modelLabel(cloud))
        }
        localModelRepository.find(settings.selectedLocalModelId)?.let { local ->
            if (local.supportAgent) {
                return ResolvedModel(localConfig(local.id), localLabel(local.displayName, local.id))
            }
        }
        providerConfigRepository.configs.value.firstOrNull { it.enabled && it.ready }?.let { fallback ->
            return ResolvedModel(fallback.toModelConfig(defaultSystemPrompt = ""), modelLabel(fallback))
        }
        return ResolvedModel(ModelConfig(baseUrl = "", apiKey = "", model = "", systemPrompt = ""), "")
    }

    /** 运行配置是否具备发起请求的必要字段。 */
    private fun isUsable(config: ModelConfig): Boolean =
        config.model.isNotBlank() && if (config.providerType == ProviderTypes.LOCAL) {
            localModelRepository.find(config.model)?.supportAgent == true
        } else {
            config.baseUrl.isNotBlank() && (config.apiKey.isNotBlank() || config.authMode != "api_key")
        }

    /** 云端模型的展示标签。 */
    private fun modelLabel(config: AiProviderConfig): String =
        listOf(config.providerName, config.modelDisplayName.ifBlank { config.model })
            .filter { it.isNotBlank() }
            .joinToString(" / ")

    /** 端侧模型的展示标签。 */
    private fun localLabel(displayName: String, id: String): String =
        listOf("本地模型", displayName.ifBlank { id }).joinToString(" / ")

    /** 构造端侧模型运行配置，协议、上下文窗口与推理参数取自模型元数据。 */
    private fun localConfig(modelId: String): ModelConfig {
        val base = providerConfigRepository.config.value.toModelConfig(defaultSystemPrompt = "")
        val model = localModelRepository.find(modelId)
        val tuning = model?.let { localModelConfigStore.effective(it, agentDefaultsState.thinkingEnabled.value) }
        val supportsAgent = model?.supportAgent == true
        return base.copy(
            providerId = "local",
            providerName = "本地模型",
            providerType = ProviderTypes.LOCAL,
            baseUrl = "",
            apiKey = "",
            model = modelId,
            modelDisplayName = model?.displayName ?: modelId,
            contextWindow = tuning?.maxNumTokens,
            supportsVision = model?.supportVision == true,
            thinkingEnabled = supportsAgent && (model?.supportThinking == true) && tuning?.thinkingEnabled == true,
            reasoningEffort = null,
            reasoningCapabilities = null,
            terminalTools = supportsAgent && base.terminalTools,
            browserTools = supportsAgent && base.browserTools,
            deviceDirectTools = supportsAgent && base.deviceDirectTools,
            deviceSensitiveReadTools = supportsAgent && base.deviceSensitiveReadTools,
            deviceSensitiveActionTools = supportsAgent && base.deviceSensitiveActionTools,
            subagentTools = false,
        )
    }

    /** 读取全局工具目录开关；端侧模型固定使用精简模式，避免完整 Schema 超出上下文窗口。 */
    private fun trimmedOptions(base: ModelConfig): AgentToolCatalogOptions {
        val userOptions = aiToolCatalogState.get().currentOptions()
        return if (base.providerType == ProviderTypes.LOCAL) userOptions.copy(compactMode = true) else userOptions
    }

    /** 按任务能力与全局模型开关裁剪运行配置，只可收窄不可放宽。 */
    private fun trimConfig(base: ModelConfig, task: ScheduledTask): ModelConfig {
        val caps = task.capabilities
        return base.copy(
            terminalTools = base.terminalTools && caps.terminalTools,
            browserTools = base.browserTools && caps.browserTools,
            deviceDirectTools = base.deviceDirectTools && (caps.deviceReadTools || caps.deviceActionTools),
            deviceSensitiveReadTools = base.deviceSensitiveReadTools && caps.deviceReadTools,
            deviceSensitiveActionTools = base.deviceSensitiveActionTools && caps.deviceActionTools,
            subagentTools = false,
        )
    }

    /** 越权工具调用返回结构化失败，使模型能区分能力被裁剪与工具不存在。 */
    private fun rejectedToolResult(name: String): com.joker.defthand.feature.ai.api.model.agent.ToolResult =
        com.joker.defthand.feature.ai.api.model.agent.ToolResult(
            content = buildJsonObject {
                put("ok", false)
                put("code", "TOOL_FORBIDDEN")
                put("message", "工具不在本次定时任务的能力范围内：" + name)
            }.toString(),
        )

    private companion object {
        /** 失败原因的展示长度上限。 */
        const val MAX_ERROR_CHARS = 300
    }
}
