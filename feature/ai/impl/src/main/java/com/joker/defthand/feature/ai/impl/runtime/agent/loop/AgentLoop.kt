package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextSession
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentConversationCodec
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptBuilder
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AgentModelFailure
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AgentModelRetry
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AssistantStopReason
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderClientFactory
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.ProviderResponse
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.providerMessageText
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.stringValue
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolArgumentNormalizer
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolScreenshotRecorder
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugPayloads
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugTrace
import java.util.UUID
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message

/** 完成校验最大尝试次数。 */
private const val MAX_VERIFY_ATTEMPTS = 2

/** 连续空回复的最大轮数。 */
private const val MAX_EMPTY_RESPONSE_COUNT = 3

/** 连续非法工具调用的最大轮数。 */
private const val MAX_INVALID_RESPONSE_COUNT = 3

/** 单轮反馈中最多列出的失败操作数。 */
private const val MAX_INEFFECTIVE_ACTIONS = 5

/** 连续非法返回终止码。 */
private const val CODE_INVALID_MODEL_RESPONSE = "MODEL_INVALID_RESPONSE"

/** 连续无界面变化的最大轮数。 */
private const val MAX_STAGNANT_ROUNDS = 3

/** 无进展终止码。 */
private const val CODE_NO_PROGRESS = "NO_PROGRESS"

/**
 * Agent 主循环。
 *
 * 以轮次为单位推进单次运行：组装请求 → 调用 Provider → 消费流式事件 → 收集助手消息 → 执行工具批次 →
 * 回填工具结果 → 进入下一轮。终止条件为助手不再发起工具调用、达到轮次上限、被取消或发生不可恢复错误。
 *
 * 一轮内的工具批次必须全部回填后才会进入下一轮，因此模型总能看到完整的一问一答记录；工具调用默认按
 * 声明顺序执行，仅当调用方允许、协议支持并行且全部调用可直接执行时改为并行，结果仍按声明顺序回填。
 *
 * 上下文压缩在每个轮次结束后判断一次，是否真正触发由上下文会话按窗口占用决定；压缩失败时保留原文并
 * 继续对话。补充指令在轮次边界注入，不打断进行中的模型请求或工具批次。
 *
 * 运行事件通过 [Flow] 交付，事件只在产生时推送，不在消费方聚合；最终正文、思考内容与上下文快照在运行
 * 正常结束时通过 [AgentRunRequest.onCompleted] 交付。运行本身在 IO 调度器上执行，阻塞式协议请求不会
 * 占用调用方线程；消费方取消收集时，运行控制被同步取消。
 *
 * 工具批次执行交由 [AgentToolBatchRunner]，事件投影交由 [AgentProviderEventProjector]，
 * 暂停与取消检查点交由 [AgentRunCheckpoints]；本类只保留轮次推进与终止判定。
 *
 * @param providerClientFactory Provider 客户端工厂
 * @param toolCatalog 工具目录组装器
 * @param contextSession 上下文会话，每次运行创建独立实例
 * @param promptBuilder 系统提示与初始消息组装器
 * @param modelRetry 模型请求重试策略
 * @param screenshots 工具操作截图记录器
 * @author Joker.X
 */
internal class AgentLoop(
    private val providerClientFactory: ProviderClientFactory,
    private val toolCatalog: DefaultAgentToolCatalog,
    private val contextSession: AgentContextSession,
    private val promptBuilder: AgentPromptBuilder,
    private val modelRetry: AgentModelRetry = AgentModelRetry(),
    private val screenshots: AgentToolScreenshotRecorder,
) {

    /** 工具批次执行器。 */
    private val toolRunner = AgentToolBatchRunner(screenshots, promptBuilder)

    /**
     * 启动一次运行。
     *
     * 事件流按产生顺序推送 [AgentEvent]；收集方取消时运行被取消，已产生的事件保持已推送状态。
     *
     * @param request 运行输入
     * @return 运行事件流
     * @author Joker.X
     */
    fun run(request: AgentRunRequest): Flow<AgentEvent> = channelFlow {
        // 无限缓冲保证阻塞式协议回调不会因为消费方较慢而丢事件
        val events = Channel<AgentEvent>(Channel.UNLIMITED)
        val producer = launch {
            try {
                execute(request) { event -> events.trySend(event) }
            } finally {
                events.close()
                // 本次运行持有的外部工具客户端在运行结束后统一释放。
                runCatching { request.onDispose?.invoke() }
            }
        }
        try {
            for (event in events) send(event)
        } finally {
            // 收集方提前结束时同步终止运行，避免阻塞式请求在后台继续推进
            if (!producer.isCompleted) request.runControl.cancel()
        }
    }.flowOn(Dispatchers.IO)

    /**
     * 执行一次完整运行。
     *
     * @param request 运行输入
     * @param emit 事件推送入口，可在任意线程调用
     * @author Joker.X
     */
    private suspend fun execute(
        request: AgentRunRequest,
        emit: (AgentEvent) -> Unit,
    ) {
        val control = request.runControl
        val operationId = request.operationId.ifBlank { UUID.randomUUID().toString() }
        val sessionId = request.sessionId.ifBlank { operationId }
        val provider = providerClientFactory.createClient(request.config)
        val eventProjector = AgentProviderEventProjector()
        val state = AgentRunState(
            request = request,
            session = contextSession.newSession(),
            sessionId = sessionId,
            provider = provider,
            emit = emit,
            runId = operationId,
        )
        if (request.toolsAllowed) {
            applyToolExposure(
                state = state,
                descriptors = toolCatalog.descriptors(request.capabilities, request.catalogOptions) + request.runDynamicTools,
                schemas = combineSchemas(
                    request.capabilities,
                    request.catalogOptions,
                    request.runDynamicTools,
                ),
            )
        }
        state.session.begin(
            operationId = operationId,
            systemMessages = promptBuilder.systemMessages(
                config = request.config,
                capabilities = request.capabilities,
                tools = state.projection.descriptors,
                extensions = request.extensions,
                compact = state.compactMode,
            ),
            snapshot = request.snapshot,
        )
        AgentToolBatchRecovery.completeInterrupted(request.history).forEach(state.session::append)
        // 纯压缩运行没有用户请求，不追加空用户消息，避免污染会话轮次与摘要边界。
        if (request.prompt.isNotBlank()) {
            val initialMessage = promptBuilder.userMessage(request.prompt, request.images)
            state.session.append(initialMessage)
            state.transcript += initialMessage
            request.onTranscriptChanged?.invoke(state.transcript.toList())
        }
        state.observeTranscriptSize()
        request.onForkHistoryProviderReady?.invoke { state.forkHistory }
        emit(
            AgentEvent.RunStarted(
                initialImages = request.images.size,
                initialImageBytes = request.images.sumOf { image -> image.bytes },
                toolCount = state.tools.size,
                terminalTools = request.config.terminalTools,
            ),
        )
        // 纯压缩模式：不发起模型请求，强制压缩后结束运行；是否可折叠由压缩器判定
        if (request.compactOnly) {
            compact(state, force = true)
            emit(AgentEvent.RunFinished(state.round, 0))
            return
        }
        // 只有实际执行过工具的自动化运行才触发完成校验，纯聊天不增加额外请求。
        var usedTools = false
        var verifyAttempts = 0
        var lastScreenFingerprint: String? = null
        var stagnantRounds = 0
        var emptyResponseCount = 0
        var invalidResponseCount = 0
        try {
            if (request.toolsAllowed) {
                val blocked = request.prepareTool?.invoke()
                AgentRunCheckpoints.awaitCheckpoint(control)
                if (blocked != null) {
                    emit(AgentEvent.RunFailed(state.round, "tool_enable_cancelled", blocked, retryable = false))
                    return
                }
            }
            while (true) {
                AgentRunCheckpoints.awaitCheckpoint(control)
                if (request.maxRounds > 0 && state.round > request.maxRounds) {
                    emit(
                        AgentEvent.RunFailed(
                            round = state.round - 1,
                            code = CODE_ROUND_LIMIT,
                            message = "本次运行达到最大轮次 " + request.maxRounds +
                                "，仍有待执行的工具调用，已停止；已完成的工具结果保留在上下文中。",
                            retryable = false,
                        ),
                    )
                    return
                }
                refreshCapabilities(state, operationId)
                if (appendSteering(state)) {
                    state.observeTranscriptSize()
                }
                // 记录本轮请求发出前的已完成历史，作为继承上下文子智能体的种子。
                state.forkHistory = state.session.messages()
                val reasoningLengthBeforeRound = state.reasoning.length
                val completed = modelRetry.complete(
                    initialRound = state.round,
                    request = ProviderRequest(
                        config = request.config,
                        messages = state.session.providerMessages(),
                        tools = if (state.brightnessAnswered) JsonArray(emptyList()) else state.tools,
                        sessionId = sessionId,
                    ),
                    debugRunId = operationId,
                    provider = provider,
                    runControl = control,
                    onEvent = emit,
                    onProviderEvent = { attemptRound, event ->
                        eventProjector.handleProviderEvent(state, attemptRound, event)
                    },
                    discardAttemptReasoning = {
                        state.reasoning.setLength(reasoningLengthBeforeRound)
                    },
                )
                state.round = completed.round
                val response = completed.response
                rejectContentFilter(response)
                var assistant = response.assistantMessage
                var assistantText = providerMessageText(assistant["content"]).trim()
                val assistantReasoning = assistant.stringValue("reasoning_content").orEmpty()
                // 流式思考增量优先；协议未流式下发时以助手消息中的思考内容补充
                if (assistantReasoning.isNotBlank() && state.reasoning.length == reasoningLengthBeforeRound) {
                    state.reasoning.append(assistantReasoning)
                }
                var rawToolCalls = assistant["tool_calls"] as? JsonArray
                var toolCalls = AgentConversationCodec.parseToolCalls(
                    rawToolCalls?.toString().orEmpty(),
                )
                // 部分模型把工具调用写在正文 XML 中；还原为 tool_calls，避免当正文结束整轮。
                if (toolCalls.isEmpty() && rawToolCalls.isNullOrEmpty()) {
                    val textCalls = AgentConversationCodec.parseTextToolCalls(assistantText)
                    if (textCalls.isNotEmpty()) {
                        assistantText = assistantText.substringBefore("<tool_call").trim()
                        assistant = buildJsonObject {
                            assistant.forEach { (key, value) -> put(key, value) }
                            put("content", JsonPrimitive(assistantText))
                            put("tool_calls", AgentConversationCodec.toolCallsJson(textCalls))
                        }
                        toolCalls = textCalls
                        rawToolCalls = assistant["tool_calls"] as? JsonArray
                        // 流式阶段已展示过 XML，结束时用清理后的正文覆盖 UI。
                        emit(
                            AgentEvent.AssistantBlockEnd(
                                round = state.round,
                                kind = AgentEvent.AssistantBlockKind.TEXT,
                                index = 0,
                                contentChars = assistantText.length,
                                replacementContent = assistantText,
                            ),
                        )
                    }
                }
                // 按工具 Schema 统一归一化模型参数，云端与端侧共用同一修复规则。
                val normalized = normalizeToolCalls(assistant, toolCalls, schemasForNormalization(state), state.projection)
                if (normalized.first !== assistant) {
                    assistant = normalized.first
                    toolCalls = normalized.second
                    rawToolCalls = assistant["tool_calls"] as? JsonArray
                }
                state.session.appendNormalizedMessage(assistant)
                state.transcript += AgentConversationCodec.fromProviderMessage(assistant)
                request.onTranscriptChanged?.invoke(state.transcript.toList())
                // 原始 tool_calls 非空但解析不出任何调用，视为非法返回；连续三次终止。
                if (!rawToolCalls.isNullOrEmpty() && toolCalls.isEmpty()) {
                    invalidResponseCount += 1
                    if (invalidResponseCount < MAX_INVALID_RESPONSE_COUNT) {
                        emit(AgentEvent.RoundFinished(state.round, "INVALID_RESPONSE_RETRY"))
                        state.round += 1
                        continue
                    }
                    throw AgentModelFailure(
                        CODE_INVALID_MODEL_RESPONSE,
                        false,
                        "模型连续 " + invalidResponseCount + " 次返回无法解析的工具调用，已停止。",
                    )
                }
                invalidResponseCount = 0
                emit(
                    AgentEvent.AssistantReceived(
                        round = state.round,
                        contentChars = assistantText.length,
                        reasoningContent = assistantReasoning,
                        toolNames = toolCalls.map { call -> call.name },
                    ),
                )
                if (toolCalls.isNotEmpty()) {
                    if (!request.toolsAllowed) {
                        throw AgentModelFailure(
                            "tool_preferences_unavailable",
                            false,
                            "工具设置读取失败，本轮仅支持对话。请在工具列表重试加载。",
                        )
                    }
                    usedTools = true
                    emptyResponseCount = 0
                    val outcomes = toolRunner.executeToolBatch(state, toolCalls, response.stopReason)
                    outcomes.forEach { outcome ->
                        val toolMessage = ConversationMessage(
                            role = AgentMessageRoles.TOOL,
                            content = outcome.result.content,
                            toolCallId = outcome.call.id,
                        )
                        state.session.append(toolMessage)
                        state.transcript += toolMessage
                    }
                    request.onTranscriptChanged?.invoke(state.transcript.toList())
                    toolRunner.appendToolImages(state, outcomes)
                    appendIneffectiveFeedback(state, outcomes)
                    // 连续观察同一界面视为无进展；三次后终止，避免模型重复观察/空转。
                    val fingerprint = screenFingerprint(outcomes)
                    if (fingerprint != null) {
                        if (fingerprint == lastScreenFingerprint) {
                            stagnantRounds += 1
                        } else {
                            lastScreenFingerprint = fingerprint
                            stagnantRounds = 0
                        }
                        if (stagnantRounds >= MAX_STAGNANT_ROUNDS) {
                            emit(
                                AgentEvent.RunFailed(
                                    round = state.round,
                                    code = CODE_NO_PROGRESS,
                                    message = "连续 " + stagnantRounds + " 轮界面没有变化，已停止。",
                                    retryable = false,
                                ),
                            )
                            return
                        }
                    }
                    state.observeTranscriptSize()
                    emit(AgentEvent.RoundFinished(state.round, response.stopReason.name))
                    compact(state)
                    state.round += 1
                    continue
                }
                state.observeTranscriptSize()
                // 助手自然结束后再检查补充指令，避免补充指令吞掉刚完成的回答
                if (appendSteering(state)) {
                    state.observeTranscriptSize()
                    emit(AgentEvent.RoundFinished(state.round, response.stopReason.name))
                    compact(state)
                    state.round += 1
                    continue
                }
                if (assistantText.isBlank() && toolCalls.isEmpty()) {
                    emptyResponseCount += 1
                    if (emptyResponseCount < MAX_EMPTY_RESPONSE_COUNT) {
                        emit(AgentEvent.RoundFinished(state.round, "EMPTY_RESPONSE_RETRY"))
                        state.round += 1
                        continue
                    }
                    throw when (response.stopReason) {
                        AssistantStopReason.OUTPUT_LIMIT -> AgentModelFailure(
                            CODE_OUTPUT_LIMIT,
                            false,
                            "模型输出额度已耗尽但未生成正文，请检查输出上限或降低思考强度。",
                        )

                        else -> AgentModelFailure(
                            CODE_EMPTY_RESPONSE,
                            false,
                            "模型未返回正文或工具调用，请检查服务商状态。",
                        )
                    }
                }
                emptyResponseCount = 0
                // 完成校验在正式结束前执行；未通过时把原因注入下一轮继续修正，最多两次。
                if (request.taskVerifyEnabled && usedTools && verifyAttempts < MAX_VERIFY_ATTEMPTS) {
                    val verification = runCatching {
                        AgentTaskVerifier.verify(
                            provider = provider,
                            request = ProviderRequest(
                                config = request.config,
                                messages = state.session.providerMessages(),
                                tools = JsonArray(emptyList()),
                                sessionId = sessionId,
                            ),
                            task = request.prompt,
                            answer = assistantText,
                            observation = latestScreenObservation(state),
                            control = control,
                        )
                    }.getOrNull()
                    if (verification?.verified == false) {
                        verifyAttempts += 1
                        val reason = verification.reason.ifBlank { "模型判断任务尚未完成" }
                        val feedback = ConversationMessage(
                            role = AgentMessageRoles.USER,
                            content = "完成校验未通过：" + reason + "\n请基于当前界面继续执行，完成后重新答复。",
                        )
                        state.session.append(feedback)
                        state.transcript += feedback
                        state.observeTranscriptSize()
                        emit(AgentEvent.RoundFinished(state.round, "VERIFY_FAILED"))
                        state.round += 1
                        continue
                    }
                }
                emit(AgentEvent.RoundFinished(state.round, response.stopReason.name))
                compact(state)
                val snapshot = state.session.checkpoint()
                emit(AgentEvent.RunFinished(state.round, assistantText.length))
                request.onCompleted(
                    ModelResponse.Text(
                        content = assistantText,
                        reasoningContent = state.reasoning.toString().trim(),
                        transcript = state.transcript.toList(),
                        contextSnapshot = snapshot,
                    ),
                )
                return
            }
        } catch (cancel: CancellationException) {
            if (control.isCancelled) {
                emit(AgentEvent.Cancelled(state.round))
            } else {
                throw cancel
            }
        } catch (failure: AgentModelFailure) {
            recordRunFailure(
                state = state,
                code = failure.code,
                message = failure.message.orEmpty(),
                retryable = failure.retryable,
                cause = failure.cause,
            )
            emit(
                AgentEvent.RunFailed(
                    round = state.round,
                    code = failure.code,
                    message = failure.message.orEmpty(),
                    retryable = failure.retryable,
                ),
            )
        } catch (failure: Exception) {
            if (control.isCancelled) {
                emit(AgentEvent.Cancelled(state.round))
            } else {
                recordRunFailure(
                    state = state,
                    code = CODE_RUN_FAILED,
                    message = failure.message ?: failure.javaClass.simpleName,
                    retryable = false,
                    cause = failure,
                )
                emit(
                    AgentEvent.RunFailed(
                        round = state.round,
                        code = CODE_RUN_FAILED,
                        message = failure.message ?: failure.javaClass.simpleName,
                        retryable = false,
                    ),
                )
            }
        }
    }

    /**
     * 写入一次运行失败调试记录。
     *
     * 只在可调试构建记录；会话标识为空时不写，异常类型与分类原因码保留在明细中。
     *
     * @param state 运行状态
     * @param code 失败原因码
     * @param message 失败说明
     * @param retryable 是否可重试
     * @param cause 底层异常
     * @author Joker.X
     */
    private fun recordRunFailure(
        state: AgentRunState,
        code: String,
        message: String,
        retryable: Boolean,
        cause: Throwable?,
    ) {
        val conversationId = state.request.sessionId
        if (!AgentDebugTrace.available || conversationId.isBlank()) return
        AgentDebugTrace.record(
            conversationId = conversationId,
            kind = AgentDebugTrace.Kind.ERROR,
            title = "运行失败 " + code,
            detail = AgentDebugPayloads.modelFailure(
                round = state.round,
                code = code,
                retryable = retryable,
                message = message,
                cause = cause,
            ),
            round = state.round,
            runId = state.runId,
        )
    }

    /**
     * 读取最近一次界面观察文本，供完成校验判断当前状态。
     *
     * @param state 运行状态
     * @return 最近一次含节点或 OCR 的工具结果，未观察到时为 null
     * @author Joker.X
     */
    private fun latestScreenObservation(state: AgentRunState): String? =
        state.transcript.asReversed().firstOrNull { message ->
            message.role == AgentMessageRoles.TOOL &&
                (message.content.contains("\"ui_nodes\"") || message.content.contains("\"ocr_text\""))
        }?.content

    /**
     * 把本轮失败的工具操作汇总成一条反馈，避免模型反复重试同一个死目标。
     *
     * 反馈写入会话消息但不进入界面转写，工具结果本身仍保留在上下文里。
     *
     * @param state 运行状态
     * @param outcomes 本轮工具结果
     * @author Joker.X
     */
    private fun appendIneffectiveFeedback(
        state: AgentRunState,
        outcomes: List<AgentToolOutcome>,
    ) {
        val failures = outcomes.mapNotNull { outcome ->
            val payload = runCatching { Json.parseToJsonElement(outcome.result.content).jsonObject }.getOrNull()
                ?: return@mapNotNull null
            if (payload["ok"]?.jsonPrimitive?.booleanOrNull != false) return@mapNotNull null
            val code = payload["code"]?.jsonPrimitive?.content.orEmpty()
            val message = payload["message"]?.jsonPrimitive?.content.orEmpty()
            val target = outcome.call.argumentsJson.take(80)
            outcome.call.name + " " + target + "：" + code + " " + message
        }.take(MAX_INEFFECTIVE_ACTIONS)
        if (failures.isEmpty()) return
        val feedback = ConversationMessage(
            role = AgentMessageRoles.USER,
            content = "以下工具操作失败或无效果，请勿重复相同操作；先重新观察或更换定位方式：\n" +
                failures.joinToString("\n") { failure -> "- " + failure },
        )
        state.session.append(feedback)
    }

    /**
     * 从本轮工具结果提取界面指纹。
     *
     * 仅使用 observe_screen 的节点列表；截图、观察编号等动态字段不参与比较。
     *
     * @param outcomes 本轮工具结果
     * @return 界面指纹；本轮没有有效观察时为 null
     * @author Joker.X
     */
    private fun screenFingerprint(outcomes: List<AgentToolOutcome>): String? {
        val observe = outcomes.firstOrNull { outcome ->
            outcome.call.name == "observe_screen" && outcome.result.content.isNotBlank()
        } ?: return null
        return runCatching {
            val payload = Json.parseToJsonElement(observe.result.content).jsonObject
            val nodes = payload["ui_nodes"]?.jsonArray ?: return@runCatching null
            val packageName = payload["package_name"]?.toString().orEmpty()
            packageName + "|" + nodes.joinToString("|") { node -> node.toString() }
        }.getOrNull()
    }

    /**
     * 按当前工具模式配置本轮初始工具集合。
     *
     * 完整模式发布全部启用工具；精简模式初始只发布元工具，其余工具等待 load_tools。
     *
     * @param state 运行状态
     * @param descriptors 完整工具条目
     * @param schemas 完整工具声明
     * @author Joker.X
     */
    private fun applyToolExposure(
        state: AgentRunState,
        descriptors: List<com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor>,
        schemas: JsonArray,
    ) {
        val compact = state.catalog.compactMode
        val discovery = state.request.discovery?.let { AgentMetaTools.discovery(state.request.discoveryHint) }
        val metaDescriptors = if (compact) AgentMetaTools.descriptors() else emptyList()
        state.descriptors = if (discovery == null) descriptors + metaDescriptors else
            descriptors.filterNot { it.name == discovery.name } + metaDescriptors + discovery
        state.compactMode = compact
        state.allToolSchemas = buildMap {
            schemas.forEach { schema ->
                val function = schema.jsonObject["function"]?.jsonObject ?: return@forEach
                val name = (function["name"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                put(name, schema.jsonObject)
            }
            discovery?.schema?.let { put(AgentMetaTools.DISCOVER, it) }
            if (compact) {
                AgentMetaTools.schemas().forEach { schema ->
                    val function = schema.jsonObject["function"]?.jsonObject ?: return@forEach
                    val name = (function["name"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                    put(name, schema.jsonObject)
                }
            }
        }
        state.loadedToolNames.clear()
        if (compact) {
            state.loadedToolNames += state.metaToolNames
        } else {
            state.loadedToolNames += state.descriptors
                .filter { descriptor -> descriptor.enabled }
                .map { descriptor -> descriptor.name }
        }
        state.refreshPublishedTools()
    }

    /**
     * 合并内置工具与本次运行专属外部工具的 Schema。
     *
     * @param capabilities 当前能力快照
     * @param options 目录开关
     * @param runDynamicTools 本次运行冻结的外部工具条目
     * @return 完整工具 Schema 数组
     * @author Joker.X
     */
    private fun combineSchemas(
        capabilities: com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities,
        options: com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions,
        runDynamicTools: List<com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor>,
    ): JsonArray = buildJsonArray {
        toolCatalog.schemas(capabilities, options).forEach { add(it) }
        runDynamicTools.forEach { descriptor ->
            if (descriptor.enabled) descriptor.schema?.let { add(it) }
        }
    }

    /**
     * 按刷新后的设备能力重建系统提示与工具目录。
     *
     * 能力快照变化时重建系统消息前缀与工具目录；上下文历史通过快照重新装载，Provider 协议不透明字段
     * 因此在能力变化后不再保留，变化本身已经改变请求前缀，缓存失效不可避免。
     *
     * @param state 运行状态
     * @param operationId 运行操作标识
     * @author Joker.X
     */
    private fun refreshCapabilities(
        state: AgentRunState,
        operationId: String,
    ) {
        if (!state.request.toolsAllowed) return
        val refreshed = state.request.capabilitiesProvider?.invoke() ?: return
        val options = state.request.currentCatalog?.invoke() ?: state.catalog
        if (refreshed == state.capabilities && state.catalog == options) return
        state.catalog = options
        state.capabilities = refreshed
        applyToolExposure(
            state = state,
            descriptors = toolCatalog.descriptors(refreshed, options) + state.request.runDynamicTools,
            schemas = combineSchemas(refreshed, options, state.request.runDynamicTools),
        )
        val snapshot = state.session.checkpoint()
        state.session.begin(
            operationId = operationId,
            systemMessages = promptBuilder.systemMessages(
                config = state.request.config,
                capabilities = refreshed,
                tools = state.projection.descriptors,
                extensions = state.request.extensions,
                compact = state.compactMode,
            ),
            snapshot = snapshot,
        )
    }

    /**
     * 归一化助手消息中的工具调用参数。
     *
     * 按工具 Schema 修复模型输出中可还原的格式偏差；参数未变化时返回原消息与原调用列表。
     *
     * @param assistant 助手消息
     * @param toolCalls 解析出的工具调用
     * @param projection 模型入口对应的动作集合
     * @param schemas 工具名到完整 Schema 的映射
     * @return 归一化后的助手消息与工具调用列表
     * @author Joker.X
     */
    private fun normalizeToolCalls(
        assistant: JsonObject,
        toolCalls: List<com.joker.defthand.feature.ai.api.model.agent.ToolCall>,
        schemas: Map<String, JsonObject>,
        projection: ModelToolProjection,
    ): Pair<JsonObject, List<com.joker.defthand.feature.ai.api.model.agent.ToolCall>> {
        if (toolCalls.isEmpty()) return assistant to toolCalls
        var changed = false
        val normalizedCalls = toolCalls.map { original ->
            // 执行策略、历史记录和审批均以具体动作为准。
            val call = projection.resolve(original)
            if (call !== original) changed = true
            val schema = schemas[call.name]
            val argumentsJson = schema?.let { AgentToolArgumentNormalizer.normalize(call.argumentsJson, it) }
                ?: call.argumentsJson
            if (argumentsJson == call.argumentsJson) {
                call
            } else {
                changed = true
                call.copy(argumentsJson = argumentsJson)
            }
        }
        if (!changed) return assistant to toolCalls
        // 按调用标识逐个合并参数，保留协议附加的思考签名等不透明字段。
        val normalizedById = normalizedCalls.associateBy { call -> call.id }
        val existingCalls = assistant["tool_calls"] as? JsonArray
        val mergedCalls = buildJsonArray {
            existingCalls?.forEach { element ->
                val call = element as? JsonObject
                val id = call?.stringValue("id").orEmpty()
                val replacement = normalizedById[id]
                if (call != null && replacement != null) {
                    val function = call["function"] as? JsonObject
                    add(
                        buildJsonObject {
                            call.forEach { (key, value) -> put(key, value) }
                            put(
                                "function",
                                buildJsonObject {
                                    function?.forEach { (key, value) -> put(key, value) }
                                    put("name", JsonPrimitive(replacement.name))
                                    put("arguments", JsonPrimitive(replacement.argumentsJson))
                                },
                            )
                        },
                    )
                } else {
                    add(element)
                }
            }
        }
        if (mergedCalls.size == normalizedCalls.size) {
            val updated = buildJsonObject {
                assistant.forEach { (key, value) -> put(key, value) }
                put("tool_calls", mergedCalls)
            }
            return updated to normalizedCalls
        }
        val updated = buildJsonObject {
            assistant.forEach { (key, value) -> put(key, value) }
            put("tool_calls", AgentConversationCodec.toolCallsJson(normalizedCalls))
        }
        return updated to normalizedCalls
    }

    /**
     * 收集用于参数归一化的工具 Schema 映射。
     *
     * 覆盖当前目录全部启用工具与元工具，确保未加载工具的参数也不会因格式偏差执行失败。
     *
     * @param state 运行状态
     * @return 工具名到完整 Schema 的映射
     * @author Joker.X
     */
    private fun schemasForNormalization(state: AgentRunState): Map<String, JsonObject> = buildMap {
        putAll(state.allToolSchemas)
        state.descriptors.forEach { descriptor ->
            descriptor.schema?.let { schema -> put(descriptor.name, schema) }
        }
        if (state.compactMode) {
            AgentMetaTools.schemas().forEach { schema ->
                val function = schema.jsonObject["function"]?.jsonObject ?: return@forEach
                val name = (function["name"] as? JsonPrimitive)?.contentOrNull ?: return@forEach
                put(name, schema.jsonObject)
            }
        }
    }

    /**
     * 注入一条待处理的补充指令。
     *
     * @param state 运行状态
     * @return 注入成功时为 true
     * @author Joker.X
     */
    private fun appendSteering(state: AgentRunState): Boolean {
        val supplement = state.request.steering?.pollSteering()?.trim().orEmpty()
        if (supplement.isEmpty()) return false
        state.brightnessOnly = false
        state.brightnessAnswered = false
        val message = ConversationMessage(
            role = AgentMessageRoles.USER,
            content = "用户补充指令：" + supplement +
                "\n\n请基于当前任务上下文继续执行，不要重复已经完成或已经验证过的操作。",
        )
        state.session.appendSupplement(message)
        state.transcript += message
        return true
    }

    /**
     * 判断是否触发上下文压缩。
     *
     * 压缩是否发生由上下文会话决定：自动压缩关闭、窗口未知或未达阈值时保留原文。压缩失败只记录失败事件，
     * 不改变上下文，也不中断对话。
     *
     * @param state 运行状态
     * @throws CancellationException 运行已取消时
     * @author Joker.X
     */
    private suspend fun compact(state: AgentRunState, force: Boolean = false) {
        // 压缩事件即时下发：开始事件必须立刻可见，否则界面在摘要请求期间没有任何进行态。
        try {
            // 仅在确认触发压缩后读取子智能体索引，避免每轮阈值判断都查询会话存储。
            val subagentsDigest = if (force || state.session.needsCompaction(state.request.config)) {
                runCatching { state.request.subagentsDigestProvider?.invoke().orEmpty() }
                    .getOrElse { error ->
                        if (error is CancellationException) throw error
                        ""
                    }
                    .trim()
            } else {
                ""
            }
            state.session.compact(
                config = state.request.config,
                sessionId = state.sessionId,
                runControl = state.control,
                force = force,
                onEvent = state.emit,
                subagentsDigest = subagentsDigest,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // 压缩失败时保留原文，对话继续
        }
    }

    /**
     * 拒绝被服务商拦截的回复。
     *
     * 被拦截的回复可能在流中途截断，半截正文与工具调用都不能进入上下文：带着不完整的签名块继续请求会被
     * 上游判定为改动思考内容，此后的请求将连续失败。
     *
     * @param response 模型响应
     * @throws AgentModelFailure 结束原因为内容过滤时
     * @author Joker.X
     */
    private fun rejectContentFilter(response: ProviderResponse) {
        if (response.stopReason != AssistantStopReason.CONTENT_FILTER) return
        throw AgentModelFailure(
            CODE_CONTENT_FILTER,
            false,
            "模型服务商拦截了本次回复，未完成的内容已丢弃；请修改触发拦截的请求后重试，或改用其他模型。",
        )
    }
}
