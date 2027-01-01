package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.impl.state.AgentCapabilitySource
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentDynamicToolSource
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentSensitiveToolPolicy
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 工具执行聚合器。
 *
 * 按工具名分派到单个工具执行器，实现 api 层的 [ToolExecutor]：Agent 主循环只提供工具名与参数文本，
 * 聚合器负责参数解析、能力复核、异常收敛与敏感标记传递。
 *
 * 未接入执行层的工具不会静默成功：已登记的工具返回 TOOL_NOT_IMPLEMENTED，未登记的工具返回
 * UNKNOWN_TOOL，模型据此调整策略。敏感标记取自工具策略与工具自身声明，任一为真即禁止原始参数
 * 与结果进入持久会话。
 *
 * [execute] 是阻塞入口，用于适配主循环的同步调用；协程内调用方可以直接使用 [dispatch]。
 *
 * 运行期登记的外部工具（如 MCP 工具）不在静态执行器列表中，分派时按名称回落到
 * [AgentDynamicToolSource] 提供的执行器；外部工具未接入执行器时与内置工具一致地返回
 * TOOL_NOT_IMPLEMENTED，不会静默成功。
 *
 * @param capabilitySource 执行前复核系统授权和连接身份，生产装配必须提供
 * @param handlers 参与分派的工具执行器列表
 * @param registry 工具需求注册表，用于区分未登记工具与未接入工具，并复核无障碍依赖
 * @param gateway 动作执行接口，用于执行前的无障碍通道复核
 * @param dynamicTools 运行期登记的外部工具来源，默认不含外部工具
 * @param exclusiveGate 屏幕与设备修改操作的共享独占闸门
 * @throws IllegalStateException 多个执行器声明同名工具时
 * @author Joker.X
 */
internal class AgentToolDispatcher(
    handlers: List<AgentToolHandler<*>>,
    private val registry: AgentToolRequirementRegistry,
    private val gateway: AgentToolActionGateway,
    private val dynamicTools: AgentDynamicToolSource = AgentDynamicToolSource.NONE,
    private val exclusiveGate: AgentToolExclusiveGate = AgentToolExclusiveGate(),
    private val capabilitySource: AgentCapabilitySource? = null,
) : ToolExecutor, AgentSuspendingToolExecutor {

    /** 工具名到执行器的映射。 */
    private val handlersByName: Map<String, AgentToolHandler<*>> = handlers.associateBy { it.name }

    init {
        check(handlersByName.size == handlers.size) { "工具执行器声明了重复的工具名" }
    }

    /** 已接入执行层的工具名集合。 */
    val supportedToolNames: Set<String>
        get() = handlersByName.keys

    /**
     * 执行一次工具调用。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     * @author Joker.X
     */
    override fun execute(toolCall: ToolCall): ToolResult = runBlocking { dispatch(toolCall) }

    /**
     * 按真实处理器校验待授权参数，不发起命令，也不持久化参数。
     * @param call 当前内置调用
     * @return 不可执行的原因，空引用表示可请求授权
     */
    fun authorizationFailure(call: ToolCall): String? {
        val handler = handlersByName[call.name] ?: return "当前工具没有本地执行器。"
        val arguments = AgentToolArguments.parse(call.argumentsJson) ?: return "参数不是合法的 JSON 对象。"
        val failure = handler.preflight(arguments) ?: return null
        return failure.payload["message"]?.jsonPrimitive?.content ?: "当前操作不可用。"
    }

    /**
     * 在协程中执行一次工具调用，供主循环与外部会话共享取消语义。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun runTool(toolCall: ToolCall): ToolResult = dispatch(toolCall)

    /**
     * 在调用方协程内执行一次工具调用，不创建额外的阻塞事件循环。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     */
    override suspend fun executeSuspend(toolCall: ToolCall): ToolResult = dispatch(toolCall)

    /**
     * 在协程中执行一次工具调用。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     * @author Joker.X
     */
    suspend fun dispatch(toolCall: ToolCall): ToolResult {
        val policySensitive = AgentSensitiveToolPolicy.isSensitive(toolCall.name)
        val result = try {
            resolve(toolCall)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            AgentToolOutcome.failure(
                code = AgentToolErrorCodes.TOOL_EXECUTION_FAILED,
                message = "工具执行异常：" + failure.javaClass.simpleName,
            )
        }
        return result.toToolResult(policySensitive, toolCall.name)
    }

    /**
     * 解析工具名并执行。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     * @author Joker.X
     */
    private suspend fun resolve(toolCall: ToolCall): AgentToolOutcome {
        val handler = handlersByName[toolCall.name] ?: return executeDynamic(toolCall)
        val requirement = registry.find(toolCall.name)
        if (requirement?.accessibility == true && !gateway.accessibilityConnected()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
                message = "无障碍服务未连接，无法执行 " + toolCall.name + "；提示用户开启无障碍服务。",
            )
        }
        val arguments = AgentToolArguments.parse(toolCall.argumentsJson)
            ?: return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "工具参数不是合法的 JSON 对象。",
            )
        return if (AgentToolExclusivePolicy.requiresExclusiveAccess(handler.name)) {
            exclusiveGate.withExclusive { checkedExecute(handler, arguments) }
        } else {
            checkedExecute(handler, arguments)
        }
    }

    /**
     * 独占排队期间可能发生断连或撤权，进入执行器前复核。
     * @param handler 已注册执行器
     * @param arguments 解码后的参数
     * @return 执行结果或结构化阻塞原因
     */
    private suspend fun checkedExecute(
        handler: AgentToolHandler<*>,
        arguments: kotlinx.serialization.json.JsonObject,
    ): AgentToolOutcome {
        val reason = capabilitySource?.snapshot()?.unavailableCode(handler.name, registry)
        if (reason != null) {
            return AgentToolOutcome.failure(reason, "工具执行条件未满足：$reason，未执行。")
        }
        if (registry.find(handler.name)?.rootRequirement != RootRequirement.REQUIRED) {
            return handler.execute(arguments)
        }
        // 排队或多条命令之间发生身份变化时，不允许沿用之前的 Root 判定。
        val parent = coroutineContext[AgentExecutionPolicy]
        return withContext(AgentExecutionPolicy { source ->
            source == PrivilegeSource.ROOT && parent?.allows?.invoke(source) != false
        }) {
            handler.execute(arguments)
        }
    }

    /**
     * 执行运行期登记的外部工具。
     *
     * 参数由外部工具自行声明，因此按通用 JSON 对象解析后原样交给执行器；执行结果按敏感内容处理，
     * 原始参数与结果不写入持久会话。执行器抛出的失败说明截断后回填给模型，使模型能区分远端服务
     * 报错与本地工具缺失。
     *
     * @param toolCall 工具调用请求
     * @return 工具执行结果
     * @author Joker.X
     */
    private suspend fun executeDynamic(toolCall: ToolCall): AgentToolOutcome {
        val registration = dynamicTools.registrations()
            .firstOrNull { candidate -> candidate.name == toolCall.name && candidate.attached }
            ?: return notImplemented(toolCall.name)
        val executor = registration.executor ?: return notImplemented(toolCall.name)
        val arguments = AgentToolArguments.parse(toolCall.argumentsJson)
            ?: return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "工具参数不是合法的 JSON 对象。",
            )
        return try {
            val text = executor.execute(arguments)
            AgentToolOutcome.success(sensitive = true) { put("result", text) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            // 外部工具的失败说明可能包含服务端错误正文，截断后作为失败原因返回。
            val detail = failure.message ?: failure.javaClass.simpleName
            AgentToolOutcome.failure(
                code = AgentToolErrorCodes.TOOL_EXECUTION_FAILED,
                message = "外部工具执行失败：" + detail.take(MAX_EXTERNAL_FAILURE_CHARS),
            )
        }
    }

    /**
     * 构造未接入执行层的失败结果。
     *
     * @param toolName 工具名
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun notImplemented(toolName: String): AgentToolOutcome =
        if (registry.find(toolName) != null) {
            AgentToolOutcome.failure(
                code = AgentToolErrorCodes.TOOL_NOT_IMPLEMENTED,
                message = "工具 " + toolName + " 已在工具注册表登记，但执行层尚未接入；改用其它可用工具。",
            )
        } else {
            AgentToolOutcome.failure(
                code = AgentToolErrorCodes.UNKNOWN_TOOL,
                message = "工具 " + toolName + " 未在工具注册表登记；使用当前工具目录中的工具。",
            )
        }

    /**
     * 把执行结果转换为工具结果契约。
     *
     * @param policySensitive 工具策略判定的敏感标记
     * @param toolName 工具名，用于失败诊断
     * @return 工具结果契约
     * @author Joker.X
     */
    private fun AgentToolOutcome.toToolResult(
        policySensitive: Boolean,
        toolName: String,
    ): ToolResult {
        val code = (payload["code"] as? JsonPrimitive)?.contentOrNull
        if (code != null) {
            // 失败只记录工具名与原因码，参数与结果内容不进入日志。
            AppLogger.d("工具执行失败：name=" + toolName + ", code=" + code)
        }
        return ToolResult(
            content = payload.toString(),
            images = images,
            sensitive = policySensitive || sensitive,
            command = command,
        )
    }

    private companion object {

        /** 外部工具失败说明最大字符数。 */
        const val MAX_EXTERNAL_FAILURE_CHARS = 200
    }
}
