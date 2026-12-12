package com.joker.defthand.feature.ai.impl.runtime.chat

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AssistantStopReason
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderClientFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequestPurpose
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderResponse
import com.joker.defthand.feature.ai.impl.state.AiReplySuggestionSettingsState
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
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
 * 对话推荐回复生成器。
 *
 * 一次运行结束后，用本轮用户提问与助手回复发起一次非流式模型请求，生成 2 到 3 条续问建议。
 * 生成属于后台增强：开关关闭、配置缺失、超时、请求失败或输出无效时静默返回空列表，
 * 既不阻塞对话主链路，也不把失败暴露给用户。
 *
 * 独立会话标识与 [ProviderRequestPurpose.SUGGESTION_GENERATION] 用途保证请求不进入主对话上下文，
 * 也不发布任何工具。本类不记录输入片段、提示词或生成结果，只允许记录不含内容的失败分类。
 *
 * @param settingsState 推荐回复开关状态
 * @param providerClientFactory Provider 客户端工厂
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AiReplySuggestionGenerator @Inject constructor(
    private val settingsState: AiReplySuggestionSettingsState,
    private val providerClientFactory: ProviderClientFactory,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /**
     * 生成对话续问建议。
     *
     * @param config 本轮运行使用的模型配置，缺失时跳过生成
     * @param userText 本轮用户提问
     * @param assistantText 本轮助手回复
     * @return 可直接展示的建议，任何失败或关闭状态都返回空列表
     * @author Joker.X
     */
    suspend fun generate(
        config: ModelConfig?,
        userText: String,
        assistantText: String,
    ): List<String> {
        // 首次水合完成后再判定开关，避免进程启动瞬间把已关闭的推荐当成开启。
        settingsState.awaitLoaded()
        if (!settingsState.enabled.value) return emptyList()
        if (config == null) return emptyList()
        val snippet = AiReplySuggestionPrompt.buildSnippet(userText, assistantText) ?: return emptyList()
        val raw = request(config.withSuggestionReasoning(), snippet) ?: return emptyList()
        return AiReplySuggestionPrompt.sanitize(raw)
    }

    /**
     * 发起一次建议生成请求。
     *
     * 请求不发布工具、不启用服务端联网；返回非正常结束、包含工具调用或正文为空时视为失败。
     * 超时后通过运行控制取消底层阻塞读取。
     *
     * @param config 建议生成配置
     * @param snippet 对话片段
     * @return 模型正文，失败时为 null
     * @author Joker.X
     */
    private suspend fun request(config: ModelConfig, snippet: String): String? {
        val messages = buildJsonArray {
            add(
                buildJsonObject {
                    put("role", AgentMessageRoles.SYSTEM)
                    put("content", AiReplySuggestionPrompt.SYSTEM_PROMPT)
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
            config = config,
            messages = messages,
            tools = JsonArray(emptyList()),
            // 独立会话标识：避免服务商按会话复用主对话的上下文。
            sessionId = "suggestion-" + UUID.randomUUID(),
            purpose = ProviderRequestPurpose.SUGGESTION_GENERATION,
        )
        val control = SuggestionRunControl()
        val work = applicationScope.async(Dispatchers.IO) {
            providerClientFactory.createClient(config).complete(
                request = request,
                runControl = control,
            )
        }
        return try {
            val response = withTimeout(SUGGESTION_TIMEOUT_MS) { work.await() }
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
     * 应用建议生成的思考强度。
     *
     * 关闭思考以降低延迟与开销；模型声明强制思考时使用其最小可用强度。
     *
     * @return 应用思考强度后的配置
     * @author Joker.X
     */
    private fun ModelConfig.withSuggestionReasoning(): ModelConfig {
        val efforts = reasoningCapabilities?.selectableEfforts.orEmpty()
        val effort = efforts.firstOrNull() ?: ReasoningEffort.OFF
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
     * 建议生成专用运行控制。
     *
     * 生成过程不暂停、不接收补充指令、不等待工具审批，只保留取消能力供超时中止底层读取。
     *
     * @author Joker.X
     */
    private class SuggestionRunControl : AgentRunControl {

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
            AgentApprovalDecision.Reject("推荐回复生成不执行工具")

        override fun resolveApproval(requestId: String, decision: AgentApprovalDecision): Boolean =
            false
    }

    private companion object {

        /** 建议生成超时时间。 */
        const val SUGGESTION_TIMEOUT_MS = 12_000L
    }
}
