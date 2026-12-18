package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentMessageRoles
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.model.subagent.SubagentActivitySnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentStepSnapshot
import com.joker.defthand.feature.ai.api.model.subagent.SubagentUsageSnapshot
import com.joker.defthand.feature.ai.api.model.subagent.takeUtf16Safe
import com.joker.defthand.feature.ai.api.model.subagent.truncateWithEllipsis
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentToolApprovalPolicy
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.CODE_CONTENT_FILTER
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.CODE_OUTPUT_LIMIT
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.CODE_ROUND_LIMIT
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolOutcome
import com.joker.defthand.feature.ai.impl.state.SubagentSettingsState
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * 子智能体执行器。
 *
 * 把一次 subagent 工具调用转换为同构的子运行：请求的系统提示与工具声明与父运行一致以复用前缀缓存，
 * 边界经执行器级护栏收窄；独立模型用于干净上下文任务，继承上下文始终沿用父模型；续接从会话存储恢复
 * 完整历史，单实例停止与父取消都转换为终态快照与结构化结果。并发由全局公平队列控制，离屏浏览器与
 * 屏幕 GUI 经资源作用域隔离，结束时统一回收。
 *
 * @param runStream 运行事件流入口
 * @param sessionStore 子智能体会话存储与活跃句柄登记
 * @param concurrencyPool 进程级公平并发池
 * @param runContextHolder 主运行上下文持有者
 * @param settingsState 子智能体设置状态
 * @param requirementRegistry 工具需求注册表
 * @param baseToolExecutor 主运行工具执行入口，延迟获取以打破装配环
 */
@Singleton
internal class SubagentExecutor @Inject constructor(
    private val runStream: AgentRunStream,
    private val sessionStore: SubagentSessionStore,
    private val concurrencyPool: SubagentConcurrencyPool,
    private val runContextHolder: SubagentRunContextHolder,
    private val settingsState: SubagentSettingsState,
    private val requirementRegistry: AgentToolRequirementRegistry,
    private val baseToolExecutor: Provider<ToolExecutor>,
) {

    /**
     * 执行一次子智能体调用。
     *
     * @param arguments 已解码的工具参数
     * @param parentToolCallId 父工具调用标识
     * @param parentRound 发起调用的父轮次
     * @param onProgress 父运行进度事件回调
     * @return 面向模型的工具结果，command 字段携带终态活动快照
     */
    suspend fun execute(
        arguments: SubagentRunArguments,
        parentToolCallId: String,
        parentRound: Int,
        onProgress: (AgentEvent.SubagentProgress) -> Unit = {},
    ): AgentToolOutcome {
        val context = runContextHolder.current.value
            ?: return errorOutcome(
                SubagentErrorCodes.SUBAGENT_CONFIG_ERROR,
                "主运行上下文不可用，当前不能派发子智能体。",
            )
        if (context.parentControl.isCancelled) throw CancellationException("父运行已取消")
        val rawPrompt = arguments.prompt.trim()
        val description = arguments.description.trim().replace(WHITESPACE, " ").takeUtf16Safe(DESCRIPTION_CHARS)
        if (rawPrompt.isEmpty()) return errorOutcome(SubagentErrorCodes.INVALID_ARGUMENTS, "prompt 不能为空")
        if (rawPrompt.length > MAX_PROMPT_CHARS) {
            return errorOutcome(
                SubagentErrorCodes.INVALID_ARGUMENTS,
                "prompt 超过 " + MAX_PROMPT_CHARS + " 字符；请拆分任务后再派发。",
            )
        }
        if (description.isEmpty()) return errorOutcome(SubagentErrorCodes.INVALID_ARGUMENTS, "description 不能为空")
        val resumeId = arguments.resume.trim()
        val requestedName = arguments.name.trim()
        val requestedFork = arguments.fork
        val requestedReadonly = arguments.readonly
        val isResume = resumeId.isNotEmpty()
        if (isResume && requestedFork) {
            return errorOutcome(
                SubagentErrorCodes.RESUME_WITH_FORK_UNAVAILABLE,
                "resume 续接已有子智能体时不得同时设置 fork=true；该子智能体已保留自身历史。",
            )
        }
        if (isResume && requestedName.isNotEmpty() && requestedName != resumeId) {
            return errorOutcome(
                SubagentErrorCodes.RESUME_WITH_RENAME_UNAVAILABLE,
                "resume 续接已有子智能体（" + resumeId + "）时不可更改其名称（收到 name=\"" + requestedName + "\"）；请省略 name 或保持一致。",
            )
        }

        val childControl = SubagentRunControl()
        val parentCancelBinding = context.parentControl.addCancelListener { childControl.cancel() }
        val record: SubagentSessionStore.SessionRecord
        val activeHandle: SubagentSessionStore.ActiveHandle
        try {
            if (isResume) {
                when (
                    val outcome = sessionStore.acquireForResume(
                        sessionScopeKey = context.sessionScopeKey,
                        subagentId = resumeId,
                        parentRunId = context.parentRunId,
                        parentToolCallId = parentToolCallId,
                        controller = childControl,
                    )
                ) {
                    is SubagentSessionStore.AcquireResumeOutcome.Ready -> {
                        record = outcome.record
                        activeHandle = outcome.handle
                    }

                    SubagentSessionStore.AcquireResumeOutcome.AlreadyRunning -> {
                        parentCancelBinding.close()
                        return errorOutcome(
                            SubagentErrorCodes.SUBAGENT_ALREADY_RUNNING,
                            "子智能体 " + resumeId + " 当前正在运行中，无法并发重入续接",
                        )
                    }

                    SubagentSessionStore.AcquireResumeOutcome.NotFound -> {
                        parentCancelBinding.close()
                        return errorOutcome(
                            SubagentErrorCodes.SUBAGENT_NOT_FOUND,
                            "未找到可续接的子智能体：" + resumeId + "（不存在或不属于当前会话）",
                        )
                    }
                }
            } else {
                val seedHistory = if (requestedFork) context.forkHistoryProvider() else emptyList()
                when (
                    val created = sessionStore.createNew(
                        sessionScopeKey = context.sessionScopeKey,
                        conversationId = context.conversationId,
                        parentRunId = context.parentRunId,
                        parentToolCallId = parentToolCallId,
                        requestedName = requestedName.ifEmpty { null },
                        description = description,
                        prompt = rawPrompt,
                        readonly = requestedReadonly,
                        forked = requestedFork,
                        initialHistory = seedHistory,
                        controller = childControl,
                    )
                ) {
                    is SubagentSessionStore.CreateOutcome.Created -> {
                        record = created.record
                        activeHandle = created.handle
                    }

                    is SubagentSessionStore.CreateOutcome.InvalidName -> {
                        parentCancelBinding.close()
                        return errorOutcome(
                            SubagentErrorCodes.INVALID_SUBAGENT_NAME,
                            "子智能体名称 \"" + created.requestedName + "\" 无效：请使用 1~32 位小写字母、数字或连字符（-），以小写字母开头，且不能使用保留名 \"lead\"。",
                        )
                    }

                    is SubagentSessionStore.CreateOutcome.DuplicateName -> {
                        parentCancelBinding.close()
                        val hint = if (created.currentlyRunning) {
                            "名称为 \"" + created.requestedName + "\" 的子智能体当前正在运行中；如需并行启动新子任务请换用不同的 name。"
                        } else {
                            "当前会话已存在名为 \"" + created.requestedName + "\" 的子智能体；若要在此前上下文基础上继续推进请改传 resume=\"" + created.requestedName + "\"，若要开启全新独立子智能体请换用不同的 name。"
                        }
                        return errorOutcome(SubagentErrorCodes.DUPLICATE_SUBAGENT_NAME, hint)
                    }
                }
            }
        } catch (cancel: CancellationException) {
            parentCancelBinding.close()
            throw cancel
        } catch (throwable: Throwable) {
            parentCancelBinding.close()
            throw throwable
        }

        val subagentId = record.subagentId
        val effectiveReadonly = record.readonly || requestedReadonly
        val effectiveForked = record.forked
        val modeLabel = SubagentActivitySnapshot.modeLabel(readonly = effectiveReadonly, forked = effectiveForked)
        settingsState.awaitLoaded()
        val settings = settingsState.settings.value
        val resolvedConfig = try {
            context.resolveConfig(settings, effectiveForked)
        } catch (throwable: Throwable) {
            // 新建任务尚未运行即配置失败时撤回占位记录，避免同名任务被无效记录占用；续接任务保留已有记录。
            if (isResume) {
                sessionStore.releaseActive(context.sessionScopeKey, subagentId)
            } else {
                sessionStore.discardCreated(context.sessionScopeKey, subagentId)
            }
            parentCancelBinding.close()
            return errorOutcome(
                SubagentErrorCodes.SUBAGENT_CONFIG_ERROR,
                throwable.message ?: "无法加载子智能体模型配置",
            )
        }
        val modelLabel = resolvedConfig.modelDisplayName.ifBlank { resolvedConfig.model }
        val tracker = SubagentStepTracker(
            subagentId = subagentId,
            modeLabel = modeLabel,
            description = description,
            prompt = rawPrompt.truncateWithEllipsis(MAX_SNAPSHOT_PROMPT_CHARS),
            model = modelLabel,
            resumed = isResume,
            readonly = effectiveReadonly,
            forked = effectiveForked,
            parentRunId = context.parentRunId,
            parentToolCallId = parentToolCallId,
            sessionScopeKey = context.sessionScopeKey,
        )
        var lastEmitNanos = 0L
        var lastEmittedJson: String? = null
        val publishSnapshot: (Boolean) -> String = { force ->
            if (!force && lastEmittedJson != null && System.nanoTime() - lastEmitNanos < PROGRESS_THROTTLE_NANOS) {
                lastEmittedJson!!
            } else {
                val encoded = tracker.wireSnapshot().encodeForWire()
                if (!force && encoded == lastEmittedJson) {
                    encoded
                } else {
                    lastEmitNanos = System.nanoTime()
                    lastEmittedJson = encoded
                    runCatching {
                        onProgress(
                            AgentEvent.SubagentProgress(
                                round = parentRound,
                                toolCallId = parentToolCallId,
                                subagentId = subagentId,
                                subagentType = modeLabel,
                                snapshotJson = encoded,
                            ),
                        )
                    }.onFailure { error -> AppLogger.d("子智能体进度发布失败", error.javaClass.simpleName) }
                    encoded
                }
            }
        }
        publishSnapshot(true)
        val resourceScope = SubagentResourceScope(
            parentBrowserKey = context.sessionScopeKey,
            parentRunId = context.parentRunId,
            subagentId = subagentId,
            isCancelled = { childControl.isCancelled || context.parentControl.isCancelled },
        )
        val resourceCancelBinding = childControl.addCancelListener { resourceScope.close() }
        var permit: SubagentConcurrencyPool.Permit? = null
        try {
            permit = concurrencyPool.acquire(
                limitProvider = { settingsState.settings.value.effectiveMaxConcurrent },
                isCancelled = { childControl.isCancelled || context.parentControl.isCancelled },
                onQueued = {
                    tracker.markQueued()
                    publishSnapshot(true)
                },
            )
            tracker.markRunning()
            publishSnapshot(true)
            val effectiveUserPrompt = if (isResume) {
                rawPrompt
            } else {
                SubagentContextEnvelope.wrapInitialPrompt(
                    subagentId = subagentId,
                    description = description,
                    prompt = rawPrompt,
                    readonly = effectiveReadonly,
                    forked = effectiveForked,
                )
            }
            val childCapabilities = context.capabilities.copy(visionAvailable = resolvedConfig.supportsVision)
            val guardedExecutor = scopedToolExecutor(
                readonly = effectiveReadonly,
                childControl = childControl,
                parentControl = context.parentControl,
                resourceScope = resourceScope,
            )
            var finalContent = ""
            var completedTranscript: List<ConversationMessage>? = null
            var latestTranscript: List<ConversationMessage>? = null
            var failureCode = ""
            var failureMessage = ""
            var cancelledEvent = false
            val childRequest = AgentRunRequest(
                config = resolvedConfig,
                prompt = effectiveUserPrompt,
                capabilities = childCapabilities,
                toolExecutor = guardedExecutor,
                runControl = childControl,
                history = record.history,
                catalogOptions = context.catalogOptions,
                extensions = context.extensions,
                approvalPolicy = AgentToolApprovalPolicy.NO_APPROVAL,
                capabilitiesProvider = context.capabilitiesProvider?.let { provider ->
                    {
                        provider().copy(visionAvailable = resolvedConfig.supportsVision)
                    }
                },
                operationId = (parentToolCallId.ifBlank { context.parentRunId }) + "-" + subagentId,
                sessionId = if (effectiveForked) {
                    context.sessionId
                } else {
                    context.sessionId + "-" + subagentId
                },
                maxRounds = settings.effectiveMaxSteps,
                recordScreenshots = false,
                onCompleted = { response ->
                    finalContent = response.content
                    completedTranscript = response.transcript
                },
                onTranscriptChanged = { transcript -> latestTranscript = transcript },
            )
            var thrown: Throwable? = null
            var thrownCancellation = false
            try {
                // 事件流由协程作用域内的子任务承载：外层取消可传播，单实例取消只结束该子任务，正常结束后自动回收。
                coroutineScope {
                    val collector = launch(SubagentToolScope(resourceScope)) {
                        runStream.run(childRequest).collect { event ->
                            when (event) {
                                is AgentEvent.RunFailed -> {
                                    failureCode = event.code
                                    failureMessage = event.message
                                }

                                is AgentEvent.Cancelled -> cancelledEvent = true
                                else -> Unit
                            }
                            val force = tracker.onEvent(event)
                            publishSnapshot(force)
                        }
                    }
                    val jobBinding = childControl.addCancelListener { collector.cancel() }
                    try {
                        collector.join()
                    } finally {
                        jobBinding.close()
                    }
                }
            } catch (cancel: CancellationException) {
                // 外层协程被取消时继续传播；仅子控制取消时在下方按失败结果收敛。
                if (!currentCoroutineIsActive()) throw cancel
                thrownCancellation = true
            } catch (throwable: Throwable) {
                thrown = throwable
            }
            val parentCancelled = context.parentControl.isCancelled
            val userStoppedSingle = activeHandle.userCancelled.get() && !parentCancelled
            val cancelled = parentCancelled || userStoppedSingle || childControl.isCancelled ||
                cancelledEvent || thrownCancellation || thrown is CancellationException
            val transcriptForHistory = latestTranscript
                ?: completedTranscript?.let { transcript ->
                    if (transcript.firstOrNull()?.role == AgentMessageRoles.USER) {
                        transcript
                    } else {
                        listOf(ConversationMessage(role = AgentMessageRoles.USER, content = effectiveUserPrompt)) + transcript
                    }
                }
            val maxStepsReached = !cancelled && failureCode == CODE_ROUND_LIMIT
            val completed = !cancelled && thrown == null && (failureCode.isEmpty() || maxStepsReached)
            if (completed) {
                val stopReason = if (maxStepsReached) {
                    SubagentActivitySnapshot.STOP_MAX_STEPS
                } else {
                    SubagentActivitySnapshot.STOP_COMPLETED
                }
                val content = finalContent.ifBlank { tracker.partialOutput() }
                tracker.markCompleted(content, stopReason)
                val updatedHistory = record.history + transcriptForHistory.orEmpty()
                sessionStore.settle(
                    record = record.copy(readonly = effectiveReadonly),
                    parentToolCallId = parentToolCallId,
                    description = description,
                    prompt = rawPrompt,
                    modelId = resolvedConfig.model,
                    modelDisplayName = modelLabel,
                    status = SubagentActivitySnapshot.STATUS_COMPLETED,
                    stopReason = stopReason,
                    updatedHistory = updatedHistory,
                    fullSteps = tracker.fullSteps(),
                    outputText = content,
                    errorText = null,
                    usage = tracker.currentUsage(),
                    totalToolSteps = tracker.toolCount(),
                    hasSensitiveReads = false,
                )
                val terminalSnapshot = publishSnapshot(true)
                return AgentToolOutcome(
                    payload = buildCompletedResult(
                        subagentId = subagentId,
                        modeLabel = modeLabel,
                        resumed = isResume,
                        readonly = effectiveReadonly,
                        forked = effectiveForked,
                        description = description,
                        modelLabel = modelLabel,
                        stopReason = stopReason,
                        toolCalls = tracker.toolCount(),
                        summary = content,
                    ),
                    command = terminalSnapshot,
                )
            }
            val partialText = tracker.partialOutput()
            val stopReason = classifyFailureStopReason(
                failureCode = failureCode,
                userStoppedSingle = userStoppedSingle,
                parentCancelled = parentCancelled || cancelled,
                cancelled = cancelled,
            )
            val errorMessage = when {
                userStoppedSingle || cancelled -> "已停止"
                failureMessage.isNotBlank() -> failureMessage
                thrown != null -> thrown?.message ?: thrown?.javaClass?.simpleName ?: "子智能体执行失败"
                else -> "子智能体执行失败"
            }
            if (cancelled) {
                tracker.markCancelled(partialText, stopReason)
            } else {
                tracker.markFailed(errorMessage, partialText, stopReason)
            }
            val updatedHistory = record.history + transcriptForHistory.orEmpty()
            sessionStore.settle(
                record = record.copy(readonly = effectiveReadonly),
                parentToolCallId = parentToolCallId,
                description = description,
                prompt = rawPrompt,
                modelId = resolvedConfig.model,
                modelDisplayName = modelLabel,
                status = if (cancelled) {
                    SubagentActivitySnapshot.STATUS_CANCELLED
                } else {
                    SubagentActivitySnapshot.STATUS_FAILED
                },
                stopReason = stopReason,
                updatedHistory = updatedHistory,
                fullSteps = tracker.fullSteps(),
                outputText = partialText,
                errorText = errorMessage,
                usage = tracker.currentUsage(),
                totalToolSteps = tracker.toolCount(),
                hasSensitiveReads = false,
            )
            val terminalSnapshot = publishSnapshot(true)
            if (parentCancelled) throw CancellationException("父运行取消，子智能体已停止")
            return AgentToolOutcome(
                payload = buildFailedResult(
                    subagentId = subagentId,
                    modeLabel = modeLabel,
                    resumed = isResume,
                    readonly = effectiveReadonly,
                    forked = effectiveForked,
                    description = description,
                    modelLabel = modelLabel,
                    cancelled = cancelled,
                    userStoppedSingle = userStoppedSingle,
                    stopReason = stopReason,
                    errorMessage = errorMessage,
                    partialOutput = partialText,
                    toolCalls = tracker.toolCount(),
                ),
                command = terminalSnapshot,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (throwable: Throwable) {
            AppLogger.e("子智能体运行失败", subagentId, throwable)
            val errorMessage = throwable.message ?: throwable.javaClass.simpleName
            tracker.markFailed(errorMessage, tracker.partialOutput(), SubagentActivitySnapshot.STOP_PROVIDER_ERROR)
            val terminalSnapshot = publishSnapshot(true)
            sessionStore.settle(
                record = record.copy(readonly = effectiveReadonly),
                parentToolCallId = parentToolCallId,
                description = description,
                prompt = rawPrompt,
                modelId = resolvedConfig.model,
                modelDisplayName = modelLabel,
                status = SubagentActivitySnapshot.STATUS_FAILED,
                stopReason = SubagentActivitySnapshot.STOP_PROVIDER_ERROR,
                updatedHistory = record.history,
                fullSteps = tracker.fullSteps(),
                outputText = tracker.partialOutput(),
                errorText = errorMessage,
                usage = tracker.currentUsage(),
                totalToolSteps = tracker.toolCount(),
                hasSensitiveReads = false,
            )
            return AgentToolOutcome(
                payload = buildFailedResult(
                    subagentId = subagentId,
                    modeLabel = modeLabel,
                    resumed = isResume,
                    readonly = effectiveReadonly,
                    forked = effectiveForked,
                    description = description,
                    modelLabel = modelLabel,
                    cancelled = false,
                    userStoppedSingle = false,
                    stopReason = SubagentActivitySnapshot.STOP_PROVIDER_ERROR,
                    errorMessage = errorMessage,
                    partialOutput = tracker.partialOutput(),
                    toolCalls = tracker.toolCount(),
                ),
                command = terminalSnapshot,
            )
        } finally {
            closeQuietly("permit") { permit?.close() }
            closeQuietly("resource_cancel_binding") { resourceCancelBinding.close() }
            closeQuietly("resource_scope") { resourceScope.close() }
            closeQuietly("parent_cancel_binding") { parentCancelBinding.close() }
            runCatching { sessionStore.releaseActive(context.sessionScopeKey, subagentId) }
        }
    }

    /**
     * 构造子智能体作用域的工具执行器。
     *
     * 执行器入口先做能力护栏，再经资源作用域串行化 GUI 或限流浏览器；被拒绝的调用返回结构化失败结果，
     * 不转发到底层执行层。
     *
     * @param readonly 是否只读
     * @param childControl 子运行控制
     * @param parentControl 父运行控制
     * @param resourceScope 资源作用域
     * @return 受限工具执行入口
     */
    private fun scopedToolExecutor(
        readonly: Boolean,
        childControl: SubagentRunControl,
        parentControl: com.joker.defthand.feature.ai.api.model.agent.AgentRunControl,
        resourceScope: SubagentResourceScope,
    ): ToolExecutor = object : ToolExecutor {

        /** 阻塞执行入口，供不使用挂起通道的旧调用方复用。 */
        override fun execute(toolCall: ToolCall): ToolResult = kotlinx.coroutines.runBlocking {
            executeSuspend(toolCall)
        }

        /** 在子运行协程内执行工具调用。 */
        override suspend fun executeSuspend(toolCall: ToolCall): ToolResult {
            if (childControl.isCancelled || parentControl.isCancelled) {
                throw CancellationException("子智能体已取消")
            }
            val decision = SubagentToolGuard.evaluate(
                toolName = toolCall.name,
                argumentsJson = toolCall.argumentsJson,
                readonly = readonly,
                registry = requirementRegistry,
            )
            return when (decision) {
                SubagentToolDecision.Allow -> resourceScope.executeGuarded(
                    toolName = toolCall.name,
                    isGuiTool = SubagentToolGuard.isGuiTool(toolCall.name, requirementRegistry),
                ) {
                    baseToolExecutor.get().executeSuspend(toolCall)
                }

                is SubagentToolDecision.Reject -> ToolResult(
                    content = buildJsonObject {
                        put("ok", false)
                        put("code", decision.code)
                        put("message", decision.message)
                    }.toString(),
                )
            }
        }
    }

    /**
     * 判断当前执行是否仍处于活动外层协程。
     *
     * @return 外层协程未取消时为 true
     */
    private suspend fun currentCoroutineIsActive(): Boolean =
        kotlinx.coroutines.currentCoroutineContext()[Job]?.isActive ?: true

    /**
     * 构造已完成结果载荷。
     *
     * @param subagentId 子智能体标识
     * @param modeLabel 模式标签
     * @param resumed 是否续接
     * @param readonly 是否只读
     * @param forked 是否继承历史
     * @param description 任务标题
     * @param modelLabel 模型展示名
     * @param stopReason 结束原因
     * @param toolCalls 工具调用次数
     * @param summary 最终汇报
     * @return 成功工具结果载荷
     */
    private fun buildCompletedResult(
        subagentId: String,
        modeLabel: String,
        resumed: Boolean,
        readonly: Boolean,
        forked: Boolean,
        description: String,
        modelLabel: String,
        stopReason: String,
        toolCalls: Int,
        summary: String,
    ): JsonObject = buildJsonObject {
        put("ok", true)
        put("subagent_id", subagentId)
        put("subagent_type", modeLabel)
        put("resumed", resumed)
        put("readonly", readonly)
        put("forked", forked)
        put("description", description)
        put("model", modelLabel)
        put("status", SubagentActivitySnapshot.STATUS_COMPLETED)
        put("stop_reason", stopReason)
        put("tool_calls", toolCalls)
        put("summary", summary)
        if (stopReason == SubagentActivitySnapshot.STOP_MAX_STEPS) {
            put(
                "notice",
                "该子智能体已触达单次步数上限（max_steps）并输出阶段交接；若仍有关键步骤未完成，可通过 resume 续接继续推进。",
            )
        }
        put(
            "resume_hint",
            "如需在此子智能体已有上下文基础上继续追问或推进，可调用 subagent(resume=\"" + subagentId + "\", description=\"...\", prompt=\"...\")。",
        )
    }

    /**
     * 构造失败或停止结果载荷。
     *
     * @param subagentId 子智能体标识
     * @param modeLabel 模式标签
     * @param resumed 是否续接
     * @param readonly 是否只读
     * @param forked 是否继承历史
     * @param description 任务标题
     * @param modelLabel 模型展示名
     * @param cancelled 是否取消类失败
     * @param userStoppedSingle 是否由用户单独停止
     * @param stopReason 结束原因
     * @param errorMessage 失败说明
     * @param partialOutput 部分输出
     * @param toolCalls 工具调用次数
     * @return 失败工具结果载荷
     */
    private fun buildFailedResult(
        subagentId: String,
        modeLabel: String,
        resumed: Boolean,
        readonly: Boolean,
        forked: Boolean,
        description: String,
        modelLabel: String,
        cancelled: Boolean,
        userStoppedSingle: Boolean,
        stopReason: String,
        errorMessage: String,
        partialOutput: String,
        toolCalls: Int,
    ): JsonObject = buildJsonObject {
        put("ok", false)
        put(
            "code",
            when {
                userStoppedSingle -> SubagentErrorCodes.STOPPED_BY_USER
                cancelled -> SubagentErrorCodes.CANCELLED
                else -> SubagentErrorCodes.RUN_FAILED
            },
        )
        put("subagent_id", subagentId)
        put("subagent_type", modeLabel)
        put("resumed", resumed)
        put("readonly", readonly)
        put("forked", forked)
        put("description", description)
        put("model", modelLabel)
        put(
            "status",
            if (cancelled) SubagentActivitySnapshot.STATUS_CANCELLED else SubagentActivitySnapshot.STATUS_FAILED,
        )
        put("stop_reason", stopReason)
        put("tool_calls", toolCalls)
        put("message", errorMessage)
        if (partialOutput.isNotBlank()) put("partial_output", partialOutput)
        if (userStoppedSingle) {
            // 用户主动停止单实例时不提供续接提示，避免主模型违背用户意图自动重启子任务。
            put(
                "next_step",
                "用户已手动停止该子智能体（" + subagentId + "）。请尊重用户意图，结合现有信息直接回复，除非用户再次要求，否则不要重启或重试该子任务。",
            )
        } else if (!cancelled) {
            val guidance = when (stopReason) {
                SubagentActivitySnapshot.STOP_CONTENT_FILTER ->
                    "上游服务商内容审核拦截了该子任务输出；请勿原样 resume，建议改写拆分任务或由主 Agent 直接处理。"

                SubagentActivitySnapshot.STOP_MAX_TOKENS ->
                    "子任务单轮输出达到长度上限；可调用 subagent(resume=\"" + subagentId + "\", description=\"" + description + "\", prompt=\"请精简输出未完结论\") 续接。"

                else ->
                    "可调用 subagent(resume=\"" + subagentId + "\", description=\"" + description + "\", prompt=\"继续完成未完部分\") 恢复执行，或由主 Agent 直接接手。"
            }
            put("next_step", guidance)
            if (stopReason != SubagentActivitySnapshot.STOP_CONTENT_FILTER) {
                put(
                    "resume_hint",
                    "subagent(resume=\"" + subagentId + "\", description=\"" + description + "\", prompt=\"继续完成未完部分\")",
                )
            }
        }
    }

    /**
     * 按失败码与取消来源分类结束原因。
     *
     * @param failureCode 子运行失败码
     * @param userStoppedSingle 是否用户单独停止
     * @param parentCancelled 是否父运行暂停或取消
     * @param cancelled 是否处于取消类终态
     * @return 活动快照结束原因
     */
    private fun classifyFailureStopReason(
        failureCode: String,
        userStoppedSingle: Boolean,
        parentCancelled: Boolean,
        cancelled: Boolean,
    ): String = when {
        userStoppedSingle -> SubagentActivitySnapshot.STOP_USER_CANCELLED
        parentCancelled || cancelled -> SubagentActivitySnapshot.STOP_PARENT_CANCELLED
        failureCode == CODE_OUTPUT_LIMIT -> SubagentActivitySnapshot.STOP_MAX_TOKENS
        failureCode == CODE_CONTENT_FILTER -> SubagentActivitySnapshot.STOP_CONTENT_FILTER
        else -> SubagentActivitySnapshot.STOP_PROVIDER_ERROR
    }

    /**
     * 构造提前返回的失败结果。
     *
     * @param code 失败原因码
     * @param message 失败说明
     * @return 失败工具结果
     */
    private fun errorOutcome(code: String, message: String): AgentToolOutcome = AgentToolOutcome(
        payload = buildJsonObject {
            put("ok", false)
            put("code", code)
            put("message", message)
        },
    )

    /**
     * 安静执行资源清理。
     *
     * @param tag 资源标签
     * @param block 清理动作
     */
    private inline fun closeQuietly(tag: String, block: () -> Unit) {
        runCatching(block).onFailure { error ->
            AppLogger.d("子智能体资源清理失败", tag, error.javaClass.simpleName)
        }
    }

    private companion object {

        /** 单次任务指令最大字符数。 */
        const val MAX_PROMPT_CHARS = 24_000

        /** 任务标题最大字符数。 */
        const val DESCRIPTION_CHARS = 120

        /** 进度快照的节流间隔纳秒数。 */
        const val PROGRESS_THROTTLE_NANOS = 200_000_000L

        /** 快照中任务指令的最大字符数。 */
        const val MAX_SNAPSHOT_PROMPT_CHARS = 4_000

        /** 空白字符匹配。 */
        val WHITESPACE = Regex("\\s+")
    }
}
