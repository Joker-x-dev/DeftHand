package com.joker.defthand.feature.ai.impl.runtime.agent.coordinator

import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentRunRequest
import com.joker.defthand.feature.ai.impl.runtime.agent.loop.AgentSteeringSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout

/**
 * Agent 运行协调器测试替身与数据构造。
 *
 * 测试只替换运行事件流与协议客户端，不访问网络与真实设备能力。
 *
 * @author Joker.X
 */

/** 测试快照等待超时毫秒数。 */
internal const val SNAPSHOT_TIMEOUT_MS = 5_000L

/**
 * 构造运行启动事件。
 *
 * @param toolCount 发布工具数量
 * @return 运行启动事件
 * @author Joker.X
 */
internal fun runStartedEvent(toolCount: Int = 2): AgentEvent.RunStarted = AgentEvent.RunStarted(
    initialImages = 0,
    initialImageBytes = 0,
    toolCount = toolCount,
    terminalTools = false,
)

/**
 * 构造触发审批的工具执行条件。
 *
 * @return 需要 Root 特权的执行条件
 * @author Joker.X
 */
internal fun approvalRequirement(): LocalToolRequirement =
    LocalToolRequirement(rootRequirement = RootRequirement.REQUIRED)

/**
 * 构造协调器测试用运行输入。
 *
 * @param control 运行控制入口
 * @param steering 补充指令读取入口
 * @param prompt 用户请求
 * @param executor 工具执行入口
 * @param onCompleted 运行完成回调
 * @return 运行输入
 * @author Joker.X
 */
internal fun coordinatorRequest(
    control: AgentRunControl,
    steering: AgentSteeringSource,
    prompt: String = "打开设置",
    executor: ToolExecutor = ToolExecutor { ToolResult("ok") },
    onCompleted: (ModelResponse.Text) -> Unit = {},
): AgentRunRequest = AgentRunRequest(
    config = ModelConfig(
        baseUrl = "https://api.example.com",
        apiKey = "sk-test",
        model = "test-model",
        systemPrompt = "",
    ),
    prompt = prompt,
    capabilities = AgentToolCapabilities(rootAvailable = false),
    toolExecutor = executor,
    runControl = control,
    steering = steering,
    onCompleted = onCompleted,
)

/**
 * 等待快照满足条件。
 *
 * @param predicate 快照条件
 * @return 满足条件的快照
 * @author Joker.X
 */
internal suspend fun AgentRunCoordinator.awaitSnapshot(
    predicate: (AgentRunSnapshot) -> Boolean,
): AgentRunSnapshot = withTimeout(SNAPSHOT_TIMEOUT_MS) { snapshot.first(predicate) }
