package com.joker.defthand.feature.ai.impl.runtime.agent.provider

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentTokenUsage
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.model.agent.AgentEndpointKind
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderCapabilities
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.local.LocalAgentEngine
import com.google.ai.edge.litertlm.tool
import com.joker.defthand.feature.ai.impl.runtime.local.LocalOpenApiTool
import com.joker.defthand.feature.ai.impl.runtime.local.LocalToolCall
import com.joker.defthand.feature.ai.impl.runtime.local.LocalToolProtocol
import com.joker.defthand.core.foundation.util.log.AppLogger
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 端侧模型协议实现。
 *
 * 把协议无关的请求投影为 [LocalAgentEngine] 可接受的对话历史，再把引擎输出归一化为统一助手消息与
 * 流式事件。端侧引擎没有原生工具调用通道，工具调用以正文 JSON 表达，由 [LocalToolProtocol] 还原成
 * 与云端一致的 `tool_calls`，因此 Agent 主循环、工具执行、审批与转录不需要为端侧增加分支。
 *
 * 正文与思考由引擎逐片交付。模型开始输出 JSON 或代码块时先缓冲，输出结束再判定是工具调用还是正文，
 * 避免把工具调用 JSON 当作正文闪现在界面上；其余内容按正常流式下发。
 *
 * 模型选择、采样参数与上下文长度由端侧模型的 AI 设置维护，本实现只消费引擎当前加载的模型，不读取
 * 请求配置中的接口地址与凭据。
 *
 * @param engine 端侧引擎访问契约
 * @author Joker.X
 */
@Singleton
internal class LocalAgentProviderClient @Inject constructor(
    private val engine: LocalAgentEngine,
) : AgentProviderClient {

    /** 协议类型。 */
    override val providerType: String = ProviderTypes.LOCAL

    /**
     * 协议能力声明。
     *
     * 正文逐片下发；工具调用以正文 JSON 表达，无法在生成过程中逐片交付参数，因此不声明工具参数流式；
     * 工具按声明顺序串行执行，不支持并行调用与图片结果。
     */
    override val capabilities: AgentProviderCapabilities = AgentProviderCapabilities(
        endpointKind = AgentEndpointKind.LOCAL,
        streamingText = true,
        streamingToolCalls = false,
        imageInput = true,
        toolResultImages = false,
        strictTools = false,
        parallelToolCalls = false,
    )

    /**
     * 执行一次端侧推理。
     *
     * 请求用途决定是否发布工具与思考：只有对话发布工具；标题、推荐、摘要等辅助请求关闭思考。
     * 取消通过后台线程轮询运行控制并调用引擎中止，生成结束或取消后立即释放。
     *
     * @param request 协议无关的模型请求
     * @param runControl 运行控制入口
     * @param onEvent 流式事件回调
     * @return 归一化后的助手消息响应
     * @throws AgentModelFailure 端侧模型不可用、推理失败或返回空内容时
     * @throws CancellationException 运行已取消时
     * @author Joker.X
     */
    override fun complete(
        request: ProviderRequest,
        runControl: AgentRunControl,
        onEvent: (ProviderEvent) -> Unit,
    ): ProviderResponse {
        runControl.throwIfCancelled()
        onEvent(ProviderEvent.RequestStarted)
        // 首个请求完成模型加载，后续请求复用同一引擎实例。
        prepareEngine()
        runControl.throwIfCancelled()

        // 只有对话发布工具；压缩保留工具声明但端侧无法调用，同样不渲染。
        val tools = if (request.purpose.allowsTools) request.effectiveTools else JsonArray(emptyList())
        val toolNames = tools.mapNotNull { element ->
            val function = (element as? JsonObject)?.get("function") as? JsonObject
            (function?.get("name") as? JsonPrimitive)?.contentOrNull
        }
        AppLogger.d("端侧工具清单", toolNames.joinToString(","))
        // 每个启用工具直接作为原生工具声明，Schema 来自工具目录，不需要逐工具适配。
        val nativeTools = tools.mapNotNull { element ->
            val function = (element as? JsonObject)?.get("function") as? JsonObject
                ?: return@mapNotNull null
            tool(LocalOpenApiTool(function.toString()))
        }
        val messages = LocalProviderMessages.toAiMessages(request.messages)
        val imageBase64 = LocalProviderMessages.lastUserImageBase64(request.messages)
        AppLogger.d(
            "端侧请求",
            "tools=" + tools.size,
            "messages=" + messages.size,
            "chars=" + messages.sumOf { message -> message.content.length },
        )
        val enableThinking = if (request.purpose.allowsTools) null else false
        // 原生工具为主；2B 模型偶尔退回正文 tool_calls JSON，保留解析作为兜底。
        val stream = LocalStreamAssembly(
            onEvent,
            parseToolCalls = tools.isNotEmpty(),
        )
        val cancelToken = Any()
        val finished = AtomicBoolean(false)
        val watchdog = thread(name = "local-ai-cancel", isDaemon = true) {
            while (!finished.get()) {
                if (runControl.isCancelled) {
                    engine.cancel(cancelToken)
                    return@thread
                }
                Thread.sleep(CANCEL_POLL_MILLIS)
            }
        }
        val response = try {
            runBlocking {
                if (nativeTools.isEmpty()) {
                    engine.chat(
                        messages = messages,
                        imageBase64 = imageBase64,
                        onDelta = { content, reasoning -> stream.onDelta(content, reasoning) },
                        enableThinking = enableThinking,
                        cancelToken = cancelToken,
                        isCancelled = { runControl.isCancelled },
                    )
                } else {
                    engine.chatWithNativeTools(
                        messages = messages,
                        imageBase64 = imageBase64,
                        onDelta = { content, reasoning -> stream.onDelta(content, reasoning) },
                        enableThinking = enableThinking,
                        cancelToken = cancelToken,
                        isCancelled = { runControl.isCancelled },
                        nativeTools = nativeTools,
                        automaticToolCalling = false,
                        onNativeToolCalls = { calls -> stream.acceptNativeToolCalls(calls) },
                    )
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException(INTERRUPTED_MESSAGE)
        } catch (error: Throwable) {
            val message = error.message ?: "端侧推理失败。"
            throw AgentModelFailure(
                CODE_INFERENCE_FAILED,
                false,
                withContextHint(message),
                error,
            )
        } finally {
            finished.set(true)
        }
        if (runControl.isCancelled) throw CancellationException(INTERRUPTED_MESSAGE)

        val success = when (response) {
            is AiResponse.Success -> response
            is AiResponse.Empty -> throw AgentModelFailure(
                CODE_EMPTY_RESPONSE,
                false,
                response.detail,
            )

            is AiResponse.Failure -> throw AgentModelFailure(
                CODE_INFERENCE_FAILED,
                false,
                response.message,
            )
        }
        val text = stream.finish(success.content)
        if (text.isBlank() && stream.toolCalls.isEmpty()) {
            throw AgentModelFailure(CODE_EMPTY_RESPONSE, false, "端侧模型返回空内容。")
        }
        if (stream.toolCalls.isNotEmpty()) {
            // 只记录工具名与数量，不记录参数，避免把设备内容写进日志。
            AppLogger.d("端侧工具调用", stream.toolCalls.size, stream.toolCalls.map { call -> call.name })
        } else if (stream.candidateRejected) {
            AppLogger.d("端侧输出形似工具调用但解析失败，按正文展示", success.content.length)
        }
        stream.emitToolCalls(stream.toolCalls)
        usageOf(success)?.let { usage -> onEvent(ProviderEvent.Usage(usage)) }
        onEvent(ProviderEvent.Completed(if (stream.toolCalls.isNotEmpty()) FINISH_REASON_TOOL_CALLS else FINISH_REASON_STOP))
        return ProviderResponse(
            buildJsonObject {
                put("role", AgentMessageRoles.ASSISTANT)
                put("content", text)
                if (stream.reasoningText.isNotBlank()) {
                    put("reasoning_content", stream.reasoningText)
                }
                put("finish_reason", if (stream.toolCalls.isNotEmpty()) {
                    FINISH_REASON_TOOL_CALLS
                } else {
                    FINISH_REASON_STOP
                })
                if (stream.toolCalls.isNotEmpty()) {
                    put("tool_calls", LocalToolProtocol.toolCallsJson(stream.toolCalls))
                }
            },
        )
    }

    /**
     * 预加载端侧引擎。
     *
     * 预加载失败不中断请求：失败原因由端侧模型状态与随后的推理结果上报。
     *
     * @throws CancellationException 请求被中断时
     * @author Joker.X
     */
    private fun prepareEngine() {
        try {
            runBlocking { engine.preload() }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (interrupted: InterruptedException) {
            Thread.currentThread().interrupt()
            throw CancellationException(INTERRUPTED_MESSAGE)
        } catch (error: Throwable) {
            // 预加载失败的详细原因由随后的推理调用上报。
        }
    }

    /**
     * 为上下文不足类失败补充可执行的调整提示。
     *
     * 端侧首次运行全量工具时系统提示可能超过默认记忆长度，原生引擎只会返回预填充错误；
     * 错误信息中补上设置入口，用户可据此调高上下文。
     *
     * @param message 原生错误信息
     * @return 带调整提示的错误信息
     * @author Joker.X
     */
    private fun withContextHint(message: String): String {
        val lower = message.lowercase()
        val overflow = lower.contains("prefill") ||
            lower.contains("context") ||
            lower.contains("token budget") ||
            lower.contains("kv cache") ||
            lower.contains("too long") ||
            lower.contains("maximum number of tokens") ||
            lower.contains("input token")
        if (overflow) {
            return message + "。请在「模型 → 本地模型 → 性能调节」调高记忆长度后重试。"
        }
        val memoryShortage = lower.contains("out of memory") ||
            lower.contains("oom") ||
            lower.contains("failed to allocate")
        if (memoryShortage) {
            return message + "。请调低记忆长度或把运行方式改为 CPU 后重试。"
        }
        return message
    }

    /**
     * 投影引擎上报的 Token 用量。
     *
     * 端侧引擎未统计时为全零，按未上报处理，避免把零值写入上下文窗口统计。
     *
     * @param success 成功响应
     * @return 用量数据，未上报时为 null
     * @author Joker.X
     */
    private fun usageOf(success: AiResponse.Success): AgentTokenUsage? {
        val usage = success.usage ?: return null
        if (usage.inputTokens <= 0 && usage.outputTokens <= 0 && usage.cachedTokens <= 0) {
            return null
        }
        return AgentTokenUsage(
            inputTokens = usage.inputTokens,
            outputTokens = usage.outputTokens,
            cachedTokens = usage.cachedTokens,
        )
    }

    /**
     * 单轮输出的流式装配。
     *
     * 负责正文与思考的逐片下发，并在输出结束时判定正文是否为工具调用。工具调用参数只在结束时
     * 整块下发，因为 JSON 在完整之前无法解析。
     *
     * @param onEvent 事件回调
     * @author Joker.X
     */
    private class LocalStreamAssembly(
        private val onEvent: (ProviderEvent) -> Unit,
        /** 仅发布工具的请求才尝试解析文本工具调用。 */
        private val parseToolCalls: Boolean,
    ) {

        /** 接收引擎返回的原生工具调用，交由 Agent 主循环执行。 */
        fun acceptNativeToolCalls(calls: List<LocalToolCall>) {
            toolCalls = calls
        }

        /** 正文缓冲。 */
        private val content = StringBuilder()

        /** 思考缓冲。 */
        private val reasoning = StringBuilder()

        /** 是否已开始正文块。 */
        private var textStarted = false

        /** 是否已开始思考块。 */
        private var thinkingStarted = false

        /** 是否已确定按正文流式下发。 */
        private var textDecided = false

        /** 是否按工具调用候选缓冲。 */
        private var candidate = false

        /** 候选内容最终未能解析为工具调用。 */
        var candidateRejected: Boolean = false
            private set

        /** 解析出的工具调用。 */
        var toolCalls: List<LocalToolCall> = emptyList()
            private set

        /** 本轮思考全文。 */
        val reasoningText: String get() = reasoning.toString()

        /**
         * 接收一段增量。
         *
         * @param piece 正文增量
         * @param thought 思考增量
         * @author Joker.X
         */
        fun onDelta(piece: String, thought: String) {
            if (thought.isNotEmpty()) {
                reasoning.append(thought)
                if (!thinkingStarted) {
                    thinkingStarted = true
                    onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.THINKING, THINKING_INDEX))
                }
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.THINKING, THINKING_INDEX, thought))
            }
            if (piece.isEmpty()) return
            content.append(piece)
            if (!textDecided) {
                // 首个正文分片决定通道：JSON 起点先缓冲，其余直接进入正文流式。
                if (parseToolCalls && LocalToolProtocol.isToolCallCandidate(content.toString())) {
                    candidate = true
                    return
                }
                textDecided = true
                textStarted = true
                onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, TEXT_INDEX))
                // 候选前缀可能已缓冲多片，按正文展示时一次性补齐，避免丢字。
                onEvent(
                    ProviderEvent.BlockDelta(
                        AgentEvent.AssistantBlockKind.TEXT,
                        TEXT_INDEX,
                        content.toString(),
                    ),
                )
                return
            }
            if (textDecided) {
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, TEXT_INDEX, piece))
            }
        }

        /**
         * 结束本轮装配并返回最终正文。
         *
         * 工具调用候选解析成功时清空正文并记录调用；解析失败按正文整体下发。
         *
         * @param finalContent 引擎返回的完整正文
         * @return 最终正文，工具调用轮次为空字符串
         * @author Joker.X
         */
        fun finish(finalContent: String): String {
            val text = finalContent.ifBlank { content.toString() }
            if (thinkingStarted) {
                onEvent(
                    ProviderEvent.BlockEnd(
                        kind = AgentEvent.AssistantBlockKind.THINKING,
                        index = THINKING_INDEX,
                        content = reasoning.toString(),
                    ),
                )
            }
            // 模型有时会在调用前后附带说明文字：正文已流式下发时，用空内容替换并转为工具调用。
            if (parseToolCalls && !candidate &&
                (text.contains(TOOL_CALLS_MARKER) || LocalToolProtocol.hasNativeToolCall(text))
            ) {
                val calls = LocalToolProtocol.parse(text)
                if (calls != null) {
                    toolCalls = calls
                    if (textStarted) {
                        onEvent(
                            ProviderEvent.BlockEnd(
                                kind = AgentEvent.AssistantBlockKind.TEXT,
                                index = TEXT_INDEX,
                                content = "",
                                replaceContent = true,
                            ),
                        )
                    }
                    return ""
                }
            }
            if (parseToolCalls && candidate) {
                val calls = LocalToolProtocol.parse(text)
                if (calls != null) {
                    toolCalls = calls
                    return ""
                }
                // 形似 JSON 但无法解析成工具调用：按正文一次性补齐，避免内容丢失。
                candidateRejected = true
                onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, TEXT_INDEX))
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, TEXT_INDEX, text))
                onEvent(
                    ProviderEvent.BlockEnd(
                        kind = AgentEvent.AssistantBlockKind.TEXT,
                        index = TEXT_INDEX,
                        content = text,
                    ),
                )
                return text
            }
            if (!textStarted && text.isNotEmpty()) {
                textStarted = true
                onEvent(ProviderEvent.BlockStart(AgentEvent.AssistantBlockKind.TEXT, TEXT_INDEX))
                onEvent(ProviderEvent.BlockDelta(AgentEvent.AssistantBlockKind.TEXT, TEXT_INDEX, text))
            }
            if (textStarted) {
                onEvent(
                    ProviderEvent.BlockEnd(
                        kind = AgentEvent.AssistantBlockKind.TEXT,
                        index = TEXT_INDEX,
                        content = text,
                    ),
                )
            }
            return text
        }

        /**
         * 下发工具调用事件。
         *
         * @param calls 工具调用列表
         * @author Joker.X
         */
        fun emitToolCalls(calls: List<LocalToolCall>) {
            calls.forEachIndexed { index, call ->
                onEvent(
                    ProviderEvent.BlockStart(
                        kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                        index = index,
                        blockId = call.id,
                        name = call.name,
                    ),
                )
                onEvent(
                    ProviderEvent.BlockDelta(
                        kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                        index = index,
                        delta = call.argumentsJson,
                    ),
                )
                onEvent(
                    ProviderEvent.BlockEnd(
                        kind = AgentEvent.AssistantBlockKind.TOOL_CALL,
                        index = index,
                        blockId = call.id,
                        name = call.name,
                        content = call.argumentsJson,
                    ),
                )
            }
        }
    }

    private companion object {

        /** 正文块序号。 */
        const val TEXT_INDEX = 0

        /** 思考块序号。 */
        const val THINKING_INDEX = 0

        /** 工具调用结束原因。 */
        const val FINISH_REASON_TOOL_CALLS = "tool_calls"

        /** 自然结束原因。 */
        const val FINISH_REASON_STOP = "stop"

        /** 端侧推理失败的原因码。 */
        const val CODE_INFERENCE_FAILED = "LOCAL_INFERENCE_FAILED"

        /** 端侧返回空内容的原因码。 */
        const val CODE_EMPTY_RESPONSE = "LOCAL_EMPTY_RESPONSE"

        /** 生成过程被外部中断的说明。 */
        const val INTERRUPTED_MESSAGE = "端侧推理已中断"

        /** 取消轮询间隔（毫秒）。 */
        const val CANCEL_POLL_MILLIS = 100L

        /** 工具调用 JSON 的标识文本，用于识别夹在说明文字里的调用。 */
        const val TOOL_CALLS_MARKER = "\"tool_calls\""

    }
}
