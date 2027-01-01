package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalDecision
import com.joker.defthand.feature.ai.api.model.agent.AgentApprovalRequest
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptBuilder
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.AssistantStopReason
import com.joker.defthand.feature.ai.impl.runtime.agent.provider.throwIfCancelled
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolSummary
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolScreenshotRecorder
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentSuspendingToolExecutor
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugPayloads
import com.joker.defthand.feature.ai.impl.runtime.debug.AgentDebugTrace
import java.util.UUID
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.subagent.SubagentToolNames

/**
 * Agent 工具批次执行。
 *
 * 结束原因不是工具调用时整批拒绝执行，避免把被截断或语义不符的调用变成真实副作用。并行执行只在
 * 调用方允许、协议声明支持、全部调用可用且无需审批时生效，结果顺序始终与调用声明顺序一致。
 * 工具异常转换为结构化失败结果回填给模型，运行取消按取消处理。
 *
 * @param screenshots 工具操作截图记录器
 * @param promptBuilder 系统提示与初始消息组装器，用于追加工具观测图片消息
 * @author Joker.X
 */
internal class AgentToolBatchRunner(
    private val screenshots: AgentToolScreenshotRecorder,
    private val promptBuilder: AgentPromptBuilder,
) {

    /**
     * 执行本轮的完整工具批次。
     *
     * 结束原因不是工具调用时整批拒绝执行，避免把被截断或语义不符的调用变成真实副作用。并行执行只在
     * 调用方允许、协议声明支持、全部调用可用且无需审批时生效，结果顺序始终与调用声明顺序一致。
     *
     * @param state 运行状态
     * @param toolCalls 本轮的工具调用
     * @param stopReason 模型响应的结束原因
     * @return 按声明顺序排列的工具结果
     * @author Joker.X
     */
    internal suspend fun executeToolBatch(
        state: AgentRunState,
        toolCalls: List<ToolCall>,
        stopReason: AssistantStopReason,
    ): List<AgentToolOutcome> {
        val round = state.round
        if (stopReason != AssistantStopReason.TOOL_USE) {
            val code = when (stopReason) {
                AssistantStopReason.OUTPUT_LIMIT -> CODE_TRUNCATED_TOOL_CALL
                else -> CODE_UNEXPECTED_TOOL_CALL
            }
            val message = when (stopReason) {
                AssistantStopReason.OUTPUT_LIMIT ->
                    "模型输出达到长度上限，工具参数可能不完整；本批调用未执行，请重新提交完整参数。"

                else ->
                    "模型在 " + stopReason.name + " 终止状态下返回了工具调用；本批调用未执行，请重新规划。"
            }
            return toolCalls.map { call ->
                rejectedOutcome(state, call.copy(round = round), code, message)
            }
        }
        val availableNames = state.availableToolNames()
        val parallel = !state.brightnessOnly && !state.compactMode && toolCalls.none { it.name == AgentMetaTools.DISCOVER } &&
            state.request.parallelToolCalls &&
            toolCalls.size > 1 &&
            (
                state.provider.capabilities.parallelToolCalls ||
                    toolCalls.all { call -> call.name == SubagentToolNames.SUBAGENT }
                ) &&
            toolCalls.all { call -> call.name in availableNames } &&
            (!state.request.catalogOptions.interactiveAuthorization || state.request.authorize != null) &&
            (state.request.authorize == null || state.request.executionReady?.let { toolCalls.all(it) } == true) &&
            toolCalls.none { call ->
                call.name !in state.approvedTools &&
                    state.request.approvalPolicy.approvalRequirement(call) != null
            }
        if (parallel) {
            AgentRunCheckpoints.awaitCheckpoint(state.control)
            toolCalls.forEach { call ->
                state.emit(
                    AgentEvent.ToolStarted(
                        round = round,
                        toolCallId = call.id,
                        name = call.name,
                        argsPreview = argsPreview(call),
                        command = imageGenStartedCommand(call.name, call.argumentsJson),
                    ),
                )
            }
            val outcomes = coroutineScope {
                toolCalls.map { call ->
                    val roundCall = call.copy(round = round)
                    async { runToolWithScreenshot(state, roundCall) }
                }.awaitAll()
            }
            outcomes.forEach { outcome -> state.emit(toolFinishedEvent(round, outcome)) }
            state.control.throwIfCancelled()
            return outcomes
        }
        val outcomes = mutableListOf<AgentToolOutcome>()
        var stopped = false
        toolCalls.forEach { call ->
            AgentRunCheckpoints.awaitCheckpoint(state.control)
            // 每个调用标识均需回填结果，避免模型协议因批次中断而缺少响应。
            if (stopped) {
                outcomes += rejectedOutcome(
                    state, call.copy(round = round), CODE_TOOL_REJECTED,
                    "同批授权中断，剩余操作已取消，请勿自动重试。",
                )
            } else {
                val outcome = executeTool(state, call, availableNames)
                outcomes += outcome
                stopped = outcome.stopBatch
            }
        }
        return outcomes
    }

    /**
     * 顺序执行一次工具调用。
     *
     * 工具未在本轮目录中发布时直接拒绝；需要审批时先推送审批事件并等待决策，拒绝的调用不产生副作用。
     *
     * @param state 运行状态
     * @param rawCall 模型发起的工具调用
     * @param availableNames 本轮可执行的工具名集合
     * @return 工具结果
     * @author Joker.X
     */
    internal suspend fun executeTool(
        state: AgentRunState,
        rawCall: ToolCall,
        availableNames: Set<String>,
    ): AgentToolOutcome {
        val round = state.round
        val call = rawCall.copy(round = round)
        if (state.brightnessAnswered) {
            return rejectedOutcome(state, call, CODE_TOOL_REJECTED, "亮度已读取，直接使用已有结果回答，不再申请权限。")
        }
        if ((state.compactMode && call.name in state.metaToolNames) ||
            (call.name == AgentMetaTools.DISCOVER && state.request.discovery != null && call.name in availableNames)
        ) {
            return executeMetaTool(state, call)
        }
        if (call.name !in availableNames) {
            return rejectedOutcome(
                state = state,
                call = call,
                code = CODE_TOOL_UNAVAILABLE,
                message = if (state.compactMode) {
                    "工具未在本轮能力目录中提供；目录中的工具先用 load_tools 加载完整参数 Schema，加载成功后下一轮再调用。"
                } else {
                    "工具未在本轮能力目录中提供，请使用当前可用工具。"
                },
            )
        }
        // 补齐系统权限不代表同意执行敏感操作，后续仍需走独立审批。
        if (state.request.catalogOptions.interactiveAuthorization && state.request.authorize == null) {
            return rejectedOutcome(state, call, CODE_TOOL_UNAVAILABLE, "当前会话没有授权入口。")
        }
        state.request.authorize?.invoke(call)?.let { reason ->
            return rejectedOutcome(state, call, CODE_TOOL_REJECTED, reason).copy(stopBatch = true)
        }
        val requirement = state.request.approvalPolicy.approvalRequirement(call)
        if (requirement != null && call.name !in state.approvedTools) {
            val preview = argsPreview(call)
            // 操作审批也必须在界面收到事件前完成登记。
            val decision = coroutineScope {
                val waiting = async(start = CoroutineStart.UNDISPATCHED) {
                    state.control.awaitApproval(
                        AgentApprovalRequest(
                            requestId = UUID.randomUUID().toString(),
                            round = round,
                            toolCallId = call.id,
                            toolName = call.name,
                            argsPreview = preview,
                            requirement = requirement,
                        ),
                    )
                }
                state.emit(
                    AgentEvent.ToolApprovalRequired(
                        round = round,
                        toolCallId = call.id,
                        name = call.name,
                        argsPreview = preview,
                        requirement = requirement,
                    ),
                )
                waiting.await()
            }
            when (decision) {
                AgentApprovalDecision.Approve -> Unit
                AgentApprovalDecision.AlwaysApprove -> state.approvedTools += call.name
                is AgentApprovalDecision.Reject -> return rejectedOutcome(
                    state = state,
                    call = call,
                    code = CODE_TOOL_REJECTED,
                    message = decision.reason.ifBlank { "用户拒绝了本次工具调用，未执行。" },
                ).copy(stopBatch = true)
            }
        }
        state.emit(
            AgentEvent.ToolStarted(
                round = round,
                toolCallId = call.id,
                name = call.name,
                argsPreview = argsPreview(call),
                command = imageGenStartedCommand(call.name, call.argumentsJson),
            ),
        )
        val outcome = runToolWithScreenshot(state, call)
        state.emit(toolFinishedEvent(round, outcome))
        return outcome
    }

    /**
     * 执行工具发现与加载元工具。
     *
     * @param state 运行状态
     * @param call 元工具调用
     * @return 元工具结果
     * @author Joker.X
     */
    private suspend fun executeMetaTool(
        state: AgentRunState,
        call: ToolCall,
    ): AgentToolOutcome {
        state.emit(
            AgentEvent.ToolStarted(
                round = state.round,
                toolCallId = call.id,
                name = call.name,
                argsPreview = argsPreview(call),
                command = imageGenStartedCommand(call.name, call.argumentsJson),
            ),
        )
        val arguments = runCatching { Json.parseToJsonElement(call.argumentsJson).jsonObject }
            .getOrDefault(emptyMap())
        recordTool(state, "元工具调用 " + call.name, call.argumentsJson)
        val result = when (call.name) {
            AgentMetaTools.DISCOVER -> ToolResult(
                content = requireNotNull(state.request.discovery).invoke(
                    (arguments["query"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    (arguments["enable"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    state.round,
                ),
            )
            AgentMetaTools.LIST -> listTools(state, arguments)
            AgentMetaTools.LOAD -> loadTools(state, arguments)
            else -> error("未知元工具：" + call.name)
        }
        val outcome = AgentToolOutcome(call, result)
        recordTool(state, "元工具结果 " + call.name, result.content)
        state.emit(toolFinishedEvent(state.round, outcome))
        return outcome
    }

    /**
     * 查询工具名称与说明，不返回参数 Schema。
     *
     * @param state 运行状态
     * @param arguments 查询参数
     * @return 工具目录结果
     * @author Joker.X
     */
    private fun listTools(
        state: AgentRunState,
        arguments: Map<String, kotlinx.serialization.json.JsonElement>,
    ): ToolResult {
        val query = (arguments["query"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
        val group = (arguments["group"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
        val candidates = state.projection.descriptors
            .asSequence()
            .filter { descriptor -> descriptor.enabled && descriptor.name !in state.metaToolNames }
            .toList()
        // 空查询只返回分组索引，避免一次性灌入全部工具说明占满上下文
        if (query.isEmpty() && group.isEmpty()) {
            val groups = candidates
                .groupBy { descriptor -> descriptor.group.ifBlank { DefaultAgentToolCatalog.EXTERNAL_TOOL_GROUP } }
                .map { (name, descriptors) ->
                    buildJsonObject {
                        put("name", name)
                        put("count", descriptors.size)
                        put("examples", JsonArray(descriptors.take(3).map { descriptor -> JsonPrimitive(descriptor.name) }))
                    }
                }
            return ToolResult(
                content = buildJsonObject {
                    put("ok", true)
                    put("groups", buildJsonArray { groups.forEach(::add) })
                    put("total", candidates.size)
                    put("hint", "请传入 query 或 group 查询具体工具；目录中的工具直接按名称用 load_tools 加载。")
                }.toString(),
            )
        }
        // 精确名称优先，其次名称前缀与包含，最后才匹配说明，保证关键词命中稳定
        val matched = candidates
            .filter { descriptor ->
                (query.isEmpty() || state.projection.entryFor(query) == descriptor.name || matchesTool(descriptor.name, descriptor.description, query)) &&
                    (group.isEmpty() || descriptor.group.contains(group, ignoreCase = true))
            }
            .sortedWith(
                compareByDescending<com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor> { descriptor ->
                    query.isNotEmpty() && descriptor.name.equals(query, ignoreCase = true)
                }.thenByDescending { descriptor ->
                    query.isNotEmpty() && descriptor.name.startsWith(query, ignoreCase = true)
                }.thenByDescending { descriptor ->
                    query.isNotEmpty() && descriptor.name.contains(query, ignoreCase = true)
                }.thenBy { descriptor -> descriptor.name },
            )
        val tools = matched
            .take(AgentMetaTools.LIST_LIMIT)
            .map { descriptor ->
                buildJsonObject {
                    put("name", descriptor.name)
                    put("summary", AgentToolSummary.of(descriptor.description))
                    // 已加载的工具在索引中标出，模型不必重复 load_tools
                    put("loaded", descriptor.name in state.loadedToolNames)
                }
            }
        return ToolResult(
            content = buildJsonObject {
                put("ok", true)
                put("tools", buildJsonArray { tools.forEach(::add) })
                put("total", matched.size)
                put("truncated", matched.size > tools.size)
                put("hint", "需要调用的工具使用 load_tools 加载完整参数 Schema，加载成功后下一轮调用。")
            }.toString(),
        )
    }

    /**
     * 判断工具是否命中查询词。
     *
     * @param name 工具名
     * @param description 工具说明
     * @param query 查询词
     * @return 命中时为 true
     * @author Joker.X
     */
    private fun matchesTool(name: String, description: String, query: String): Boolean =
        name.contains(query, ignoreCase = true) || description.contains(query, ignoreCase = true)

    /**
     * 加载指定工具的完整 Schema，供下一轮模型调用。
     *
     * @param state 运行状态
     * @param arguments 加载参数
     * @return 加载结果
     * @author Joker.X
     */
    private fun loadTools(
        state: AgentRunState,
        arguments: Map<String, kotlinx.serialization.json.JsonElement>,
    ): ToolResult {
        val names = (arguments["names"] as? JsonArray)
            ?.mapNotNull { element -> (element as? JsonPrimitive)?.contentOrNull }
            ?.map { name -> name.trim() }
            ?.filter { name -> name.isNotEmpty() }
            ?.distinct()
            .orEmpty()
        if (names.isEmpty()) {
            return ToolResult(
                content = buildJsonObject {
                    put("ok", false)
                    put("code", "INVALID_TOOL_NAMES")
                    put("message", "names 不能为空")
                }.toString(),
            )
        }
        val enabled = state.projection.descriptors
            .filter { descriptor -> descriptor.enabled && descriptor.name !in state.metaToolNames }
            .associateBy { descriptor -> descriptor.name }
        val requested = names.associateWith(state.projection::entryFor)
        val loaded = requested.values.filter { name -> enabled[name]?.schema != null }.distinct()
        val unknown = names.filterNot { name -> requested[name] in loaded }
        state.loadedToolNames += loaded
        state.refreshPublishedTools()
        return ToolResult(
            content = buildJsonObject {
                put("ok", true)
                put("loaded", buildJsonArray { loaded.forEach { name -> add(JsonPrimitive(name)) } })
                put("unknown", buildJsonArray { unknown.forEach { name -> add(JsonPrimitive(name)) } })
                if (loaded.isNotEmpty()) {
                    put("hint", "下一轮可直接调用已加载工具：" + loaded.joinToString(", ") + "。")
                }
                // 未知名称补充最接近的候选，避免模型在 2B 规模下反复猜测工具名
                if (unknown.isNotEmpty()) {
                    val suggestions = unknown.flatMap { name ->
                        enabled.keys.filter { candidate -> candidate.contains(name, ignoreCase = true) || name.contains(candidate, ignoreCase = true) }
                    }.distinct().take(5)
                    if (suggestions.isNotEmpty()) {
                        put("suggestions", buildJsonArray { suggestions.forEach { name -> add(JsonPrimitive(name)) } })
                    }
                }
            }.toString(),
        )
    }

    /**
     * 执行一次工具并记录耗时与操作截图。
     *
     * 耗时只覆盖工具本身，截图采集在计时之后进行；截图失败只返回 null，不改变工具结果。
     *
     * @param state 运行状态
     * @param call 工具调用
     * @return 带耗时与截图路径的工具结果
     * @author Joker.X
     */
    internal suspend fun runToolWithScreenshot(
        state: AgentRunState,
        call: ToolCall,
    ): AgentToolOutcome {
        recordTool(state, "调用 " + call.name, call.argumentsJson)
        val startedAtMillis = System.currentTimeMillis()
        val startedNanos = System.nanoTime()
        val result = withContext(
            ToolInvocationScope(
                round = call.round,
                toolCallId = call.id,
                toolName = call.name,
                emit = state.emit,
            ),
        ) {
            executeToolSafely(state, call)
        }
        val elapsedMs = ((System.nanoTime() - startedNanos) / NANOS_PER_MILLI).coerceAtLeast(0L)
        val screenshotPath = if (state.request.recordScreenshots) {
            screenshots.capture(
                conversationId = state.request.sessionId,
                toolCallId = call.id,
                toolName = call.name,
                startedAtMillis = startedAtMillis,
                result = result,
            )
        } else {
            null
        }
        val outcome = AgentToolOutcome(
            call = call,
            result = result.copy(elapsedMs = elapsedMs, screenshotPath = screenshotPath),
        )
        if (state.brightnessOnly && successOf(result) == true && state.descriptors.any { it.name == call.name && !it.external }) {
            // 只认可具有实际数值的当前用户亮度结果，缺值、失败及其他设置不提前结束。
            val payload = Json.parseToJsonElement(result.content).jsonObject
            state.brightnessAnswered = when (call.name) {
                "get_display_state" -> (payload["brightness_percent"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.isFinite() == true
                "get_setting" -> payload["namespace"] == JsonPrimitive("system") &&
                    payload["key"] == JsonPrimitive("screen_brightness") && payload["present"] == JsonPrimitive(true) &&
                    (payload["value"] as? JsonPrimitive)?.content?.toIntOrNull() != null
                else -> false
            }
        }
        val resultTitle = buildString {
            append("结果 ").append(call.name)
            append(" · ").append(outcome.result.elapsedMs).append("ms")
            if (outcome.result.sensitive) append(" · 敏感")
            if (outcome.result.images.isNotEmpty()) {
                append(" · 图片").append(outcome.result.images.size)
            }
        }
        recordTool(state, resultTitle, outcome.result.content)
        return outcome
    }

    /**
     * 执行工具并归类异常。
     *
     * 工具层异常转换为结构化失败结果回填给模型，使模型可以调整策略；运行已取消时按取消处理。
     *
     * @param state 运行状态
     * @param call 工具调用
     * @return 工具结果
     * @throws CancellationException 运行已取消时
     * @author Joker.X
     */
    internal suspend fun executeToolSafely(
        state: AgentRunState,
        call: ToolCall,
    ): ToolResult = try {
        // 操作审批期间可能发生撤权、关闭工具或切换会话。
        if (state.request.executionReady?.invoke(call) == false) {
            ToolResult(content = errorContent(CODE_TOOL_REJECTED, "会话、工具设置或授权发生变化，未执行。"))
        } else if (!state.claimSubmission(call)) {
            ToolResult(content = errorContent(CODE_TOOL_REJECTED, "该时钟请求已提交，禁止重放。请检查系统时钟确认结果。"))
        } else {
            state.request.toolExecutor.executeSuspend(call)
        }
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (failure: Exception) {
        if (state.control.isCancelled) throw CancellationException("工具执行已取消")
        ToolResult(
            content = errorContent(
                code = CODE_TOOL_ERROR,
                message = failure.message ?: failure.javaClass.simpleName,
            ),
        )
    }

    /**
     * 构造未执行的工具结果。
     *
     * @param state 运行状态
     * @param call 工具调用
     * @param code 拒绝原因码
     * @param message 面向模型的拒绝说明
     * @return 工具结果
     * @author Joker.X
     */
    internal fun rejectedOutcome(
        state: AgentRunState,
        call: ToolCall,
        code: String,
        message: String,
    ): AgentToolOutcome {
        state.emit(
            AgentEvent.ToolStarted(
                round = state.round,
                toolCallId = call.id,
                name = call.name,
                argsPreview = argsPreview(call),
                command = imageGenStartedCommand(call.name, call.argumentsJson),
            ),
        )
        val outcome = AgentToolOutcome(call, ToolResult(content = errorContent(code, message)))
        recordTool(
            state = state,
            title = "拒绝 " + call.name,
            detail = AgentDebugPayloads.rejectedTool(call.argumentsJson, outcome.result.content),
        )
        state.emit(toolFinishedEvent(state.round, outcome))
        return outcome
    }

    /**
     * 构造工具结束事件。
     *
     * @param round 轮次序号
     * @param outcome 工具结果
     * @return 工具结束事件
     * @author Joker.X
     */
    /**
     * 生图工具启动时的初始展示负载，使聊天在结果返回前即可展示占位卡片与提示词摘要。
     *
     * @param toolName 工具名
     * @param argumentsJson 工具参数 JSON
     * @return 生图初始负载文本，非生图工具或参数非法时为 null
     * @author Joker.X
     */
    private fun imageGenStartedCommand(toolName: String, argumentsJson: String): String? =
        if (toolName == com.joker.defthand.feature.ai.impl.runtime.imagegen.ImageGenToolCatalog.TOOL_NAME) {
            com.joker.defthand.feature.ai.impl.runtime.imagegen.GeneratedImageActivityPayload
                .initialFromArguments(argumentsJson)?.encode()
        } else {
            null
        }

    internal fun toolFinishedEvent(
        round: Int,
        outcome: AgentToolOutcome,
    ): AgentEvent.ToolFinished = AgentEvent.ToolFinished(
        round = round,
        toolCallId = outcome.call.id,
        name = outcome.call.name,
        resultSummary = summarizeResult(outcome.result),
        imageCount = outcome.result.images.size,
        imageBytes = outcome.result.images.sumOf { image -> image.bytes },
        success = successOf(outcome.result),
        sensitive = outcome.result.sensitive,
        command = outcome.result.command,
        elapsedMs = outcome.result.elapsedMs,
        screenshotPath = outcome.result.screenshotPath,
        resultContent = outcome.result.content,
        argumentsJson = outcome.call.argumentsJson,
        executedStep = AgentToolStepParser.parse(outcome.call, outcome.result),
    )

    /**
     * 把工具返回的图片追加为一条观测消息。
     *
     * 协议不支持在工具结果消息中携带图片，图片以独立用户消息回传，并在文本中注明来源工具；
     * 整批只追加一条消息，避免逐条图片消息打断工具结果与助手消息的对应关系。
     *
     * @param state 运行状态
     * @param outcomes 本轮工具结果
     * @author Joker.X
     */
    internal fun appendToolImages(
        state: AgentRunState,
        outcomes: List<AgentToolOutcome>,
    ) {
        // 无视觉能力的模型不追加任何工具图片，避免协议拒绝或图像被当作文本。
        if (!state.capabilities.visionAvailable) return
        val imageOutcomes = outcomes.filter { outcome -> outcome.result.images.isNotEmpty() }
        if (imageOutcomes.isEmpty()) return
        val toolNames = imageOutcomes
            .map { outcome -> outcome.call.name }
            .distinct()
            .joinToString(separator = ", ")
        val message = promptBuilder.userMessage(
            text = "以下为工具 " + toolNames + " 返回的观测图片。",
            images = imageOutcomes.flatMap { outcome -> outcome.result.images },
        )
        state.session.append(message)
        state.transcript += message
    }

    /**
     * 生成工具参数预览。
     *
     * @param call 工具调用
     * @return 长度受限的参数文本
     * @author Joker.X
     */
    internal fun argsPreview(call: ToolCall): String {
        val text = call.argumentsJson.trim()
        return if (text.length <= PREVIEW_CHARS) text else text.take(PREVIEW_CHARS) + "…"
    }

    /**
     * 写入一条工具调用调试记录。
     *
     * 仅在可调试构建记录；会话标识为空时不写，避免把无会话运行写入错误位置。
     *
     * @param state 运行状态
     * @param title 记录标题
     * @param detail 原始明细
     * @author Joker.X
     */
    private fun recordTool(state: AgentRunState, title: String, detail: String) {
        val conversationId = state.request.sessionId
        if (!AgentDebugTrace.available || conversationId.isBlank()) return
        AgentDebugTrace.record(
            conversationId = conversationId,
            kind = AgentDebugTrace.Kind.TOOL,
            title = title,
            detail = detail,
            round = state.round,
            runId = state.runId,
        )
    }

    /**
     * 生成工具结果摘要。
     *
     * @param result 工具结果
     * @return 长度受限的结果文本
     * @author Joker.X
     */
    internal fun summarizeResult(result: ToolResult): String {
        val text = result.content.trim().ifEmpty { "（空结果）" }
        return if (text.length <= SUMMARY_CHARS) text else text.take(SUMMARY_CHARS) + "…"
    }

    /**
     * 从结构化结果中读取成功标记。
     *
     * @param result 工具结果
     * @return 结果中的 ok 字段，缺失或无法解析时为 null
     * @author Joker.X
     */
    internal fun successOf(result: ToolResult): Boolean? = runCatching {
        (Json.parseToJsonElement(result.content).jsonObject["ok"] as? JsonPrimitive)?.booleanOrNull
    }.getOrNull()

    /**
     * 构造结构化失败结果。
     *
     * @param code 原因码
     * @param message 说明文本
     * @return JSON 结果文本
     * @author Joker.X
     */
    internal fun errorContent(
        code: String,
        message: String,
    ): String = buildJsonObject {
        put("ok", false)
        put("code", code)
        put("message", message)
    }.toString()

}