package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfile
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunStream
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentToolApprovalPolicy
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.DefaultAgentToolCatalog
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentSuspendingToolExecutor
import java.util.UUID
import java.util.concurrent.CancellationException
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions

/**
 * 子代理执行器。
 *
 * 把一次派发转换为受限的嵌套运行：工具目录按档案裁剪、子代理工具与前台交互工具永久剔除、
 * 继承主运行的设备能力与目录开关但只能收窄，系统提示替换为子代理身份与档案角色指令。
 * 嵌套运行复用同一套 [AgentRunStream] 与工具执行层，不修改主循环实现。
 *
 * 失败隔离：嵌套运行的异常、模型失败与工具失败都转换为结构化结果，不向上抛出；
 * 只有协程取消（主运行被取消）继续向上传播，使主链路保持正确的取消语义。
 *
 * 嵌套深度上限为 1 层：[AgentToolCatalogOptions.subagentTools] 关闭，工具目录因此不发布
 * 子代理工具；受限执行入口再拒绝同名调用，两层保证子代理无法再发起子代理。
 *
 * @param runStream 运行事件流入口
 * @param toolCatalog 工具目录组装器，用于计算主运行已发布的工具
 * @param profileCatalog 档案目录
 * @param runContextHolder 主运行继承上下文
 * @param activities 子代理活动登记表
 * @param concurrencyGate 并发闸门
 * @param baseToolExecutor 主运行的工具执行入口，延迟获取以打破装配环
 * @author Joker.X
 */
@Singleton
internal class SubagentExecutor @Inject constructor(
    private val runStream: AgentRunStream,
    private val toolCatalog: DefaultAgentToolCatalog,
    private val profileCatalog: SubagentProfileCatalog,
    private val runContextHolder: SubagentRunContextHolder,
    private val activities: SubagentActivityRegistry,
    private val concurrencyGate: SubagentConcurrencyGate,
    private val baseToolExecutor: Provider<ToolExecutor>,
) {

    /**
     * 执行一次子任务。
     *
     * @param profileName 档案名，空字符串表示默认档案
     * @param task 任务描述
     * @param description 任务标签
     * @return 子代理运行结果
     * @author Joker.X
     */
    suspend fun execute(
        profileName: String,
        task: String,
        description: String,
    ): SubagentRunResult {
        val label = description.trim().replace(WHITESPACE, " ").take(DESCRIPTION_CHARS)
        if (task.isBlank()) {
            return SubagentRunResult.rejected(
                profileName = profileName,
                description = label,
                code = SubagentErrorCodes.PROFILE_INVALID,
                message = "子任务描述为空，无法派发。",
            )
        }
        val context = runContextHolder.current.value
        if (context == null) {
            return SubagentRunResult.rejected(
                profileName = profileName,
                description = label,
                code = SubagentErrorCodes.CONTEXT_UNAVAILABLE,
                message = "主运行尚未建立继承上下文，当前不能派发子代理。",
            )
        }
        val profile = profileCatalog.resolve(profileName)
        if (profile == null) {
            val target = profileName.trim().ifEmpty { SubagentBuiltinProfiles.DEFAULT_NAME }
            return SubagentRunResult.rejected(
                profileName = target,
                description = label,
                code = SubagentErrorCodes.PROFILE_UNAVAILABLE,
                message = "子代理档案 " + target + " 不存在或已停用；先调用 " +
                    SubagentToolNames.PROFILE + " 查看可用档案。",
            )
        }
        if (!concurrencyGate.tryAcquire()) {
            return SubagentRunResult.rejected(
                profileName = profile.name,
                description = label,
                code = SubagentErrorCodes.CONCURRENCY_LIMIT,
                message = "同时运行的子代理已达上限 " + SubagentConcurrencyGate.MAX_CONCURRENT +
                    "，等已有子代理返回后再派发，或减少并行数量。",
            )
        }
        return try {
            runNested(profile, task.trim(), label, context)
        } finally {
            // 成功、失败与取消都归还名额，避免单次异常永久占用并发。
            concurrencyGate.release()
        }
    }

    /**
     * 构造并执行嵌套运行。
     *
     * @param profile 子代理档案
     * @param task 任务描述
     * @param description 任务标签
     * @param context 继承上下文
     * @return 子代理运行结果
     * @author Joker.X
     */
    private suspend fun runNested(
        profile: SubagentProfile,
        task: String,
        description: String,
        context: SubagentRunContext,
    ): SubagentRunResult {
        val subagentId = UUID.randomUUID().toString()
        val tracker = SubagentStepTracker(
            subagentId = subagentId,
            profileName = profile.name,
            description = description,
            task = task,
        )
        activities.publish(tracker.snapshot())
        val publishedNames = toolCatalog
            .descriptors(context.capabilities, context.catalogOptions)
            .filter { descriptor -> descriptor.enabled }
            .map { descriptor -> descriptor.name }
        val allowedNames = SubagentToolPolicy.allowedTools(profile, publishedNames)
        val nestedOptions = context.catalogOptions.copy(
            // 子代理不再发布子代理工具，嵌套深度固定为 1 层。
            subagentTools = false,
            // 定时任务管理工具与任务自作用域工具不向子代理开放。
            scheduledTaskManage = false,
            scheduledTaskSelfRun = false,
            disabledTools = SubagentToolPolicy.disabledTools(publishedNames, allowedNames),
        )
        val childConfig = childConfig(profile, context.config)
        val childTools = childToolExecutor(allowedNames)
        val control = SubagentRunControl()
        var finalContent = ""
        val request = AgentRunRequest(
            config = childConfig,
            prompt = task,
            capabilities = context.capabilities,
            toolExecutor = childTools,
            runControl = control,
            catalogOptions = nestedOptions,
            approvalPolicy = AgentToolApprovalPolicy.NO_APPROVAL,
            operationId = subagentId,
            sessionId = SESSION_PREFIX + subagentId,
            maxRounds = MAX_SUBTASK_ROUNDS,
            onCompleted = { response -> finalContent = response.content },
        )
        try {
            runStream.run(request).collect { event ->
                if (tracker.onEvent(event)) {
                    activities.publish(tracker.snapshot())
                }
            }
        } catch (cancel: CancellationException) {
            tracker.markCancelled()
            activities.publish(tracker.snapshot())
            throw cancel
        } catch (failure: Exception) {
            // 子代理失败不污染主链路：异常收敛为结果，由工具处理器回传失败原因。
            AppLogger.e("子代理运行失败", profile.name, failure)
            tracker.markFailed(failure.message ?: failure.javaClass.simpleName)
        }
        if (tracker.status() == SubagentStatus.COMPLETED) {
            tracker.markCompleted(finalContent)
        } else if (tracker.status() == SubagentStatus.RUNNING) {
            tracker.markFailed("子代理运行未返回结果，请减少任务范围后重试。")
        }
        val snapshot = tracker.snapshot()
        activities.publish(snapshot)
        return SubagentRunResult(
            subagentId = subagentId,
            profileName = profile.name,
            description = description,
            status = snapshot.status,
            output = snapshot.output,
            errorCode = when (snapshot.status) {
                SubagentStatus.CANCELLED -> SubagentErrorCodes.CANCELLED
                SubagentStatus.FAILED -> SubagentErrorCodes.RUN_FAILED
                SubagentStatus.RUNNING, SubagentStatus.COMPLETED -> ""
            },
            errorMessage = snapshot.error.orEmpty(),
            toolCalls = snapshot.toolCalls,
            rounds = snapshot.rounds,
            currentAction = snapshot.currentAction,
        )
    }

    /**
     * 构造子代理的模型配置。
     *
     * 继承主运行的模型、上下文窗口与推理参数，只替换系统提示并关闭子代理工具分组；
     * 不提升任何工具分组开关，写入能力由工具筛选单独控制。
     *
     * @param profile 子代理档案
     * @param inherited 主运行模型配置
     * @return 子代理模型配置
     * @author Joker.X
     */
    private fun childConfig(
        profile: SubagentProfile,
        inherited: ModelConfig,
    ): ModelConfig = inherited.copy(
        systemPrompt = SubagentPrompts.systemPrompt(profile),
        subagentTools = false,
        supportsSearchSuggestions = false,
    )

    /**
     * 构造子代理的工具执行入口。
     *
     * 在分派到主执行层之前先复核工具名：子代理工具直接拒绝（递归禁止），未被档案允许的工具
     * 返回结构化失败，使模型能区分「能力被裁剪」与「工具不存在」。
     *
     * @param allowedNames 允许调用的工具名
     * @return 受限工具执行入口
     * @author Joker.X
     */
    private fun childToolExecutor(allowedNames: Set<String>): ToolExecutor =
        object : ToolExecutor, AgentSuspendingToolExecutor {
            override fun execute(call: ToolCall): ToolResult = rejection(call) ?: baseToolExecutor.get().execute(call)

            override suspend fun runTool(call: ToolCall): ToolResult {
                rejection(call)?.let { result -> return result }
                val base = baseToolExecutor.get()
                // 主执行层支持协程入口时直接挂起调用，使子代理内部也响应取消与共享闸门等待
                return if (base is AgentSuspendingToolExecutor) {
                    base.runTool(call)
                } else {
                    withContext(Dispatchers.IO) { base.execute(call) }
                }
            }

            /**
             * 校验工具是否被子代理规则拒绝。
             *
             * @param call 工具调用
             * @return 拒绝结果；允许调用时为 null
             * @author Joker.X
             */
            private fun rejection(call: ToolCall): ToolResult? =
                when {
                    call.name in SubagentToolNames.ALL -> rejectedToolResult(
                        code = SubagentErrorCodes.RECURSION_DENIED,
                        message = "子代理内不能再次发起子代理；直接使用当前可用工具完成任务。",
                    )

                    call.name !in allowedNames -> rejectedToolResult(
                        code = SubagentErrorCodes.TOOL_FORBIDDEN,
                        message = "当前子代理档案不允许调用工具 " + call.name + "；" +
                            "改用可用工具，或在最终回复中说明需要主 Agent 完成的部分。",
                    )

                    else -> null
                }
        }

    /**
     * 构造被拒绝的工具结果。
     *
     * @param code 失败原因码
     * @param message 失败说明
     * @return 工具结果
     * @author Joker.X
     */
    private fun rejectedToolResult(code: String, message: String): ToolResult = ToolResult(
        content = buildJsonObject {
            put("ok", false)
            put("code", code)
            put("message", message)
        }.toString(),
    )

    private companion object {

        /** 单次子任务的模型轮次上限。 */
        const val MAX_SUBTASK_ROUNDS = 24

        /** 子代理会话标识前缀。 */
        const val SESSION_PREFIX = "subagent-"

        /** 任务标签最大字符数。 */
        const val DESCRIPTION_CHARS = 120

        /** 空白字符匹配。 */
        val WHITESPACE = Regex("\\s+")
    }
}
