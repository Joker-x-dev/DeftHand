package com.joker.defthand.feature.ai.impl.runtime.chat

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.datastore.AiConversationTitleSettings
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.model.agent.toModelConfig
import com.joker.defthand.feature.ai.api.repository.AiConversationRepository
import com.joker.defthand.feature.ai.api.repository.AiProviderConfigRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelConfigStoreRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AssistantStopReason
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderClientFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequestPurpose
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderResponse
import com.joker.defthand.feature.ai.impl.state.AiConversationTitleSettingsState
import com.joker.defthand.feature.ai.impl.state.AiSettingsState
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 会话标题生成器。
 *
 * 首轮运行正常结束后，用首条用户输入与首轮助手回复发起一次非流式模型请求，生成极简标题并写回
 * 会话表。标题生成属于后台增强：未启用、超时、请求失败或用户已手动改名时静默保留既有标题，
 * 既不会阻塞对话主链路，也不会把失败暴露给用户。
 *
 * 生成失败时显式回落为首条用户消息的截断标题；会话仓库在写入首条用户消息时也会先写入同样的
 * 回落标题，本类只在此基础上用模型结果替换。
 *
 * 隐私边界：提示词只包含首轮输入与回复的截断文本，不含图片、工具结果与历史消息；本类不记录
 * 输入片段、提示词或生成结果，只允许记录不含内容的失败分类。
 *
 * @param titleSettingsState 标题设置状态
 * @param providerConfigRepository 供应商配置仓库
 * @param localModelRepository 端侧模型仓库
 * @param localModelConfigStore 端侧模型推理属性仓库
 * @param settingsState AI 设置状态，提供当前选中的端侧模型
 * @param conversationRepository 会话仓库
 * @param providerClientFactory Provider 客户端工厂
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AiConversationTitleGenerator @Inject constructor(
    private val titleSettingsState: AiConversationTitleSettingsState,
    private val providerConfigRepository: AiProviderConfigRepository,
    private val localModelRepository: LocalModelRepository,
    private val localModelConfigStore: LocalModelConfigStoreRepository,
    private val settingsState: AiSettingsState,
    private val conversationRepository: AiConversationRepository,
    private val providerClientFactory: ProviderClientFactory,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /**
     * 安排一次标题生成。
     *
     * 只有首轮运行且会话标识有效时才会进入后台任务；方法本身立即返回，不阻塞对话主链路。
     *
     * @param conversationId 会话标识
     * @param userText 首条用户输入
     * @param assistantText 首轮助手回复
     * @param runConfig 本次运行使用的模型配置，跟随当前模型时直接复用
     * @param firstTurn 是否为会话首轮运行
     * @author Joker.X
     */
    fun schedule(
        conversationId: String?,
        userText: String,
        assistantText: String,
        runConfig: ModelConfig,
        firstTurn: Boolean,
    ) {
        if (!firstTurn || conversationId.isNullOrBlank()) return
        if (userText.isBlank() && assistantText.isBlank()) return
        applicationScope.launch {
            generate(
                conversationId = conversationId,
                userText = userText,
                assistantText = assistantText,
                runConfig = runConfig,
            )
        }
    }

    /**
     * 执行标题生成并写回会话。
     *
     * 只覆盖自动回落标题；用户已改名或其他运行已写入标题时保持原值。
     *
     * @param conversationId 会话标识
     * @param userText 首条用户输入
     * @param assistantText 首轮助手回复
     * @param runConfig 本次运行使用的模型配置
     * @author Joker.X
     */
    private suspend fun generate(
        conversationId: String,
        userText: String,
        assistantText: String,
        runConfig: ModelConfig,
    ) {
        val settings = titleSettingsState.settings.value
        if (!settings.enabled) return
        val fallback = AiConversationTitlePrompt.fallbackTitle(userText)
        val conversation = runCatching { conversationRepository.findConversation(conversationId) }
            .getOrNull() ?: return
        if (conversation.title.isNotBlank() && conversation.title != fallback) return

        val config = resolveConfig(settings.providerConfigId, runConfig) ?: return
        val snippet = AiConversationTitlePrompt.buildUserInputSnippet(userText, assistantText)
            ?: return
        val generated = requestTitle(config, snippet, conversationId)
        val title = AiConversationTitlePrompt.sanitizeTitle(generated.orEmpty()) ?: fallback
        if (title.isBlank()) return
        runCatching { conversationRepository.rename(conversationId, title) }
    }

    /**
     * 解析标题生成使用的模型配置。
     *
     * 指定配置存在且启用时优先使用；配置已删除、停用或未指定时回落到本次运行配置。
     *
     * @param providerConfigId 设置中的供应商配置标识
     * @param runConfig 本次运行使用的模型配置
     * @return 标题生成配置，无法解析时为 null
     * @author Joker.X
     */
    private fun resolveConfig(providerConfigId: String, runConfig: ModelConfig): ModelConfig? {
        if (providerConfigId.isBlank()) return runConfig
        if (providerConfigId == AiConversationTitleSettings.LOCAL_CONFIG_ID) {
            return localConfig(runConfig)
        }
        val saved = providerConfigRepository.configs.value.firstOrNull { config ->
            config.configId == providerConfigId && config.enabled
        } ?: return runConfig
        return runCatching { saved.toModelConfig(defaultSystemPrompt = "") }.getOrNull()
    }

    /**
     * 解析端侧标题生成配置。
     *
     * 对话本身已在端侧时直接复用运行配置；否则使用当前选中的端侧模型，并按模型设置补齐
     * 上下文窗口与思考默认值。端侧模型未选择或已卸载时回落到本次运行配置，标题生成不因此中断。
     *
     * @param runConfig 本次运行使用的模型配置
     * @return 端侧标题生成配置
     * @author Joker.X
     */
    private fun localConfig(runConfig: ModelConfig): ModelConfig {
        if (runConfig.providerType == ProviderTypes.LOCAL) return runConfig
        val modelId = settingsState.uiState.value.selectedLocalModelId.takeIf { it.isNotBlank() }
            ?: localModelRepository.models.value.firstOrNull()?.id
            ?: return runConfig
        val model = localModelRepository.find(modelId) ?: return runConfig
        val tuning = localModelConfigStore.effective(model)
        return ModelConfig(
            providerId = LOCAL_PROVIDER_ID,
            providerName = LOCAL_PROVIDER_NAME,
            providerType = ProviderTypes.LOCAL,
            baseUrl = "",
            apiKey = "",
            model = model.id,
            modelDisplayName = model.displayName,
            contextWindow = tuning.maxNumTokens,
            systemPrompt = "",
        )
    }

    /**
     * 发起一次标题生成请求。
     *
     * 请求不发布工具、不启用服务端联网；返回非正常结束、包含工具调用或正文为空时视为失败。
     * 超时后通过运行控制取消底层阻塞读取。
     *
     * @param config 标题生成配置
     * @param snippet 对话片段
     * @param sessionId 会话标识
     * @return 模型正文，失败时为 null
     * @author Joker.X
     */
    private suspend fun requestTitle(
        config: ModelConfig,
        snippet: String,
        sessionId: String,
    ): String? {
        val target = config.withTitleReasoning()
        val messages = buildJsonArray {
            add(
                buildJsonObject {
                    put("role", AgentMessageRoles.SYSTEM)
                    put("content", AiConversationTitlePrompt.SYSTEM_PROMPT)
                },
            )
            add(
                buildJsonObject {
                    put("role", AgentMessageRoles.USER)
                    put("content", snippet)
                },
            )
        }
        val request = ProviderRequest(
            config = target,
            messages = messages,
            tools = JsonArray(emptyList()),
            sessionId = sessionId,
            purpose = ProviderRequestPurpose.TITLE_GENERATION,
        )
        val control = TitleRunControl()
        val work = applicationScope.async(Dispatchers.IO) {
            providerClientFactory.createClient(target).complete(
                request = request,
                runControl = control,
            )
        }
        return try {
            val response = withTimeout(TITLE_TIMEOUT_MS) { work.await() }
            if (response.stopReason != AssistantStopReason.END_TURN) return null
            if ((response.assistantMessage["tool_calls"] as? JsonArray)?.isNotEmpty() == true) {
                return null
            }
            response.assistantText()
        } catch (timeout: TimeoutCancellationException) {
            control.cancel()
            work.cancel()
            null
        } catch (cancel: CancellationException) {
            control.cancel()
            work.cancel()
            throw cancel
        } catch (failure: Exception) {
            control.cancel()
            work.cancel()
            null
        }
    }

    /**
     * 应用标题生成的思考强度。
     *
     * 设置未指定强度时选择模型可用的最低强度（优先关闭思考）；模型声明强制思考时使用其最小可用项。
     *
     * @return 应用思考强度后的配置
     * @author Joker.X
     */
    private fun ModelConfig.withTitleReasoning(): ModelConfig {
        val efforts = reasoningCapabilities?.selectableEfforts.orEmpty()
        val requested = titleSettingsState.settings.value.resolvedReasoningEffort
        val effort = requested
            ?: efforts.firstOrNull()
            ?: ReasoningEffort.OFF
        val normalized = reasoningCapabilities?.normalize(effort) ?: effort
        return copy(
            reasoningEffort = normalized,
            thinkingEnabled = normalized.enablesReasoning,
        )
    }

    /**
     * 提取助手正文。
     *
     * 兼容字符串正文与内容块数组两种归一化形态；无文本时返回 null。
     *
     * @return 助手正文
     * @author Joker.X
     */
    private fun ProviderResponse.assistantText(): String? {
        val content = assistantMessage["content"] ?: return null
        return when (content) {
            is JsonPrimitive -> content.contentOrNull
            is JsonArray -> content.mapNotNull { block ->
                block.jsonObject["text"]?.jsonPrimitive?.contentOrNull
            }.joinToString("").takeIf { it.isNotBlank() }

            else -> null
        }
    }

    /**
     * 标题生成专用运行控制。
     *
     * 生成过程不暂停、不接收补充指令、不等待工具审批，只保留取消能力供超时中止底层读取。
     *
     * @author Joker.X
     */
    private class TitleRunControl : AgentRunControl {

        /** 取消标记。 */
        private val cancelled = AtomicBoolean(false)

        override val isCancelled: Boolean
            get() = cancelled.get()

        override val isPaused: Boolean
            get() = false

        override val isAwaitingApproval: Boolean
            get() = false

        override val hasPendingSteering: Boolean
            get() = false

        override fun cancel() {
            cancelled.set(true)
        }

        override fun pause() = Unit

        override fun resume() = Unit

        override fun steer(text: String): Boolean = false

        override suspend fun awaitApproval(request: AgentApprovalRequest): AgentApprovalDecision =
            AgentApprovalDecision.Reject("标题生成不执行工具")

        override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean =
            false
    }

    private companion object {

        /** 标题生成超时时间。 */
        const val TITLE_TIMEOUT_MS = 15_000L

        /** 端侧模型 Provider 标识。 */
        const val LOCAL_PROVIDER_ID = "local"

        /** 端侧模型 Provider 展示名。 */
        const val LOCAL_PROVIDER_NAME = "本地模型"
    }
}
