package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.AgentContextSnapshot
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ModelConfig
import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import com.joker.defthand.feature.ai.api.model.agent.ModelResponse
import com.joker.defthand.feature.ai.api.model.agent.ToolExecutor
import com.joker.defthand.feature.ai.impl.runtime.agent.prompt.AgentPromptExtensions

/**
 * 单次 Agent 运行的输入。
 *
 * 把模型配置、设备能力、工具执行器与运行控制收敛为一次调用的完整参数：循环不读取偏好存储、
 * 不创建设备能力快照，也不感知工具实现，全部由调用方组装后传入。
 *
 * [snapshot] 与 [history] 用于恢复既有会话，二者择一：提供快照时按快照恢复消息与轮次计数，
 * 提供历史时逐条追加。两者同时提供会造成消息重复。
 *
 * [toolExecutor] 由调用方按当前可执行能力注入；[capabilities] 是工具目录发布的唯一依据，
 * 与执行器能力不一致时，目录可能发布无法执行的工具。
 *
 * @param config 本次运行的模型配置
 * @param prompt 用户当前请求
 * @param capabilities 本次运行的设备能力快照
 * @param toolExecutor 工具执行入口
 * @param runControl 运行控制入口
 * @param images 当前请求附带的图片
 * @param displayImages 本轮用户消息展示用的图片 data URL，不受模型视觉能力限制
 * @param history 此前的会话消息
 * @param snapshot 恢复用的上下文快照
 * @param catalogOptions 工具目录开关与单工具禁用集合
 * @param extensions 系统提示扩展段落集合
 * @param approvalPolicy 工具审批策略
 * @param steering 补充指令读取入口
 * @param capabilitiesProvider 设备能力刷新入口，返回值与当前快照不同时按新能力重建系统提示与工具目录
 * @param operationId 运行操作标识，为空时由循环生成
 * @param sessionId Provider 会话标识，为空时取 [operationId]
 * @param maxRounds 允许的模型请求轮次上限，小于等于 0 表示不限制
 * @param parallelToolCalls 是否允许同一轮内并行执行互不依赖的工具调用
 * @param onCompleted 运行正常结束时交付最终结果
 * @param taskVerifyEnabled 是否在自动化运行结束前执行完成校验
 * @param onTranscriptChanged 本次运行产生的转写变化回调，用于中断时保留已完成的部分上下文
 * @param subagentsDigestProvider 上下文压缩时提供可续接子智能体索引，为空时不附带索引
 * @author Joker.X
 */
internal data class AgentRunRequest(
    val config: ModelConfig,
    val prompt: String,
    val capabilities: AgentToolCapabilities,
    val toolExecutor: ToolExecutor,
    val runControl: AgentRunControl,
    val images: List<ModelImage> = emptyList(),
    val displayImages: List<String> = emptyList(),
    val history: List<ConversationMessage> = emptyList(),
    val snapshot: AgentContextSnapshot? = null,
    val catalogOptions: AgentToolCatalogOptions = AgentToolCatalogOptions(),
    val extensions: AgentPromptExtensions = AgentPromptExtensions.EMPTY,
    /** 前台工具授权等待入口。返回拒绝原因时不得执行原调用。 */
    val authorize: (suspend (ToolCall) -> String?)? = null,
    /** 并发分派与操作确认后复检，不能触发授权界面。 */
    val executionReady: ((ToolCall) -> Boolean)? = null,
    val approvalPolicy: AgentToolApprovalPolicy = AgentToolApprovalPolicy.NO_APPROVAL,
    val steering: AgentSteeringSource? = null,
    val capabilitiesProvider: (() -> AgentToolCapabilities)? = null,
    val operationId: String = "",
    val sessionId: String = operationId,
    val maxRounds: Int = DEFAULT_MAX_ROUNDS,
    val parallelToolCalls: Boolean = false,
    /** 是否为纯压缩运行：跳过模型请求，直接执行压缩并结束。 */
    val compactOnly: Boolean = false,

    /** 本轮允许发布与执行工具。工具偏好读取失败时仅允许普通对话。 */
    val toolsAllowed: Boolean = true,

    /** 是否在每次工具执行后保存一张操作截图；关闭时不采集、不写盘。 */
    val recordScreenshots: Boolean = true,
    val onCompleted: (ModelResponse.Text) -> Unit = {},

    /** 是否在自动化运行结束前执行完成校验；纯聊天不触发。 */
    val taskVerifyEnabled: Boolean = false,

    /** 本次运行专属的外部工具目录条目（如冻结的 MCP 工具快照），与内置工具合并发布，不读取可变全局外部表。 */
    val runDynamicTools: List<AgentToolDescriptor> = emptyList(),

    /** 运行结束时调用一次的清理回调，用于释放本次运行持有的外部工具客户端。 */
    val onDispose: (() -> Unit)? = null,
    /** 本次运行转写变化回调；参数为包含本轮用户输入与已完成助手、工具消息的转写副本。 */
    val onTranscriptChanged: ((List<ConversationMessage>) -> Unit)? = null,

    /** 父历史提供者就绪回调；参数读取截至当前轮开始前已完成的历史消息，供继承上下文子智能体取种子。 */
    val onForkHistoryProviderReady: (((() -> List<ConversationMessage>)) -> Unit)? = null,

    /** 上下文压缩时提供已持久化的子智能体索引；仅在真正执行压缩时读取，为空时不附带索引。 */
    val subagentsDigestProvider: (suspend () -> String)? = null,
    /** 高置信单项指令在首次推理前检查工具开关。 */
    val prepareTool: (suspend () -> String?)? = null,
    /** 仅前台主聊天提供的能力查询入口。 */
    val discovery: (suspend (String, String, Int) -> String)? = null,
    /** 会话内用户修改工具偏好后的目录快照。 */
    val currentCatalog: (() -> AgentToolCatalogOptions)? = null,
    /** 按当前输入匹配的本地能力提示。 */
    val discoveryHint: String = "",
) {

    companion object {

        /** 默认模型请求轮次上限，超出后终止运行并保留已完成的工具结果。 */
        const val DEFAULT_MAX_ROUNDS = 64
    }
}
