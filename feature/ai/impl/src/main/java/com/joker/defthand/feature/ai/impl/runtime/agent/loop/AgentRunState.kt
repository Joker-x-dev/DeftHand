package com.joker.defthand.feature.ai.impl.runtime.agent.loop

import java.util.concurrent.ConcurrentHashMap
import com.joker.defthand.feature.ai.api.model.agent.AgentEvent
import com.joker.defthand.feature.ai.api.model.agent.AgentRunControl
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCapabilities
import com.joker.defthand.feature.ai.api.model.agent.AgentToolDescriptor
import com.joker.defthand.feature.ai.api.model.agent.ConversationMessage
import com.joker.defthand.feature.ai.api.model.agent.ToolCall
import com.joker.defthand.feature.ai.api.model.agent.ToolResult
import com.joker.defthand.feature.ai.impl.runtime.agent.AgentProviderClient
import com.joker.defthand.feature.ai.impl.runtime.agent.context.AgentContextSession
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray

/**
 * 单次运行的可变状态。
 *
 * 每次运行独立创建，运行之间不共享消息、计数与审批记录。
 *
 * @param request 运行输入
 * @param session 本次运行的上下文会话
 * @param sessionId Provider 会话标识
 * @param provider 协议客户端
 * @param emit 事件推送入口
 * @param runId 本次运行的唯一调试标识
 * @author Joker.X
 */
internal class AgentRunState(
    val request: AgentRunRequest,
    val session: AgentContextSession,
    val sessionId: String,
    val provider: AgentProviderClient,
    val emit: (AgentEvent) -> Unit,
    val runId: String = "",
) {

    /** 运行控制入口。 */
    val control: AgentRunControl
        get() = request.runControl

    /** 本次运行产生的持久会话消息。 */
    val transcript: MutableList<ConversationMessage> = mutableListOf()

    /** 本次运行累积的思考内容。 */
    val reasoning: StringBuilder = StringBuilder()

    /** 本次运行内已获准始终执行的工具名。 */
    val approvedTools: MutableSet<String> = linkedSetOf()

    /** 已提交的时钟调用标识，仅在本次运行中保留。 */
    private val clockSubmissions = ConcurrentHashMap.newKeySet<String>()

    /**
     * 时钟请求提交后即使无法回读也不重放同一调用。
     * @param call 已通过操作审批的调用
     * @return 是否允许首次提交或执行非时钟操作
     */
    fun claimSubmission(call: ToolCall): Boolean {
        if (call.name != "set_alarm" && call.name != "set_timer") return true
        return clockSubmissions.add(call.name + "/" + call.id)
    }

    /** 单项亮度查询完成后仅生成回复，补充指令到来时解除限制。 */
    var brightnessAnswered = false

    /** 仅匹配明确的亮度数值查询，不影响调节亮度或包含其他任务的请求。 */
    var brightnessOnly = Regex(
        """(?i)(?:(?:请|帮我|请帮我)?(?:查询|查看|读取|查一下|看看|看一下)?(?:当前|现在)?(?:的)?(?:屏幕)?亮度(?:是多少|多少)?|(?:read |check |what is )?(?:the )?(?:current )?(?:screen )?brightness(?: only)?)[？?。.!！]*""",
    ).matches(request.prompt.trim()) && request.images.isEmpty()

    /** 当前轮次序号。 */
    var round: Int = 1

    /** 当前设备能力快照。 */
    var capabilities: AgentToolCapabilities = request.capabilities

    /** 当前工具条目。 */
    var descriptors: List<AgentToolDescriptor> = emptyList()

    /** 模型入口与实际执行动作的映射，按本轮授权范围生成。 */
    var projection = ModelToolProjection(emptyList())

    /** 当前发布给模型的工具声明。 */
    var tools: JsonArray = JsonArray(emptyList())

    /** 是否启用精简工具模式。 */
    var compactMode: Boolean = false

    /** 截至当前轮开始前已完成的历史消息快照，供继承上下文子智能体读取。 */
    var forkHistory: List<ConversationMessage> = emptyList()

    /** 本轮完整工具 Schema 映射，按工具名索引。 */
    var allToolSchemas: Map<String, JsonObject> = emptyMap()

    /** 当前已加载、可被模型调用的工具名。 */
    val loadedToolNames: MutableSet<String> = linkedSetOf()

    /** 精简模式下始终可用的工具名。 */
    val metaToolNames: Set<String> = if (request.discovery == null) AgentMetaTools.names else AgentMetaTools.names + AgentMetaTools.DISCOVER

    /** 当前轮次实际采用的开关快照。 */
    var catalog = request.catalogOptions

    /**
     * 当前允许执行的工具名：精简模式只允许已加载工具，完整模式允许全部启用工具。
     *
     * @return 可执行工具名集合
     * @author Joker.X
     */
    fun availableToolNames(): Set<String> {
        if (compactMode) return descriptors.filter { it.enabled && projection.entryFor(it.name) in loadedToolNames }
            .mapTo(linkedSetOf()) { it.name }
        return descriptors.filter { it.enabled }.mapTo(linkedSetOf()) { it.name }
    }

    /**
     * 根据已加载工具重建发布给模型的 Schema。
     *
     * @author Joker.X
     */
    fun refreshPublishedTools() {
        // 完整与按需加载使用相同入口，仅发布当前可用的动作。
        projection = ModelToolProjection(descriptors.map { it.copy(schema = allToolSchemas[it.name]) })
        tools = buildJsonArray {
            projection.descriptors.forEach { descriptor ->
                if (!descriptor.enabled || (compactMode && descriptor.name !in loadedToolNames)) return@forEach
                descriptor.schema?.let { schema -> add(schema) }
            }
        }
    }

    /**
     * 记录 transcript 规模。
     *
     * @author Joker.X
     */
    fun observeTranscriptSize() {
        session.observeTranscriptSize(transcript.size)
    }
}

/**
 * 单次工具调用的执行结果。
 *
 * @param call 工具调用
 * @param result 工具结果
 * @property stopBatch 授权中断时取消同批后续操作
 * @author Joker.X
 */
internal data class AgentToolOutcome(
    val call: ToolCall,
    val result: ToolResult,
    val stopBatch: Boolean = false,
)

/** 工具参数预览最大字符数。 */
internal const val PREVIEW_CHARS = 200

/** 工具结果摘要最大字符数。 */
internal const val SUMMARY_CHARS = 400

/** 达到轮次上限失败码。 */
internal const val CODE_ROUND_LIMIT = "ROUND_LIMIT_EXCEEDED"

/** 模型返回空回复失败码。 */
internal const val CODE_EMPTY_RESPONSE = "MODEL_EMPTY_RESPONSE"

/** 模型输出额度耗尽失败码。 */
internal const val CODE_OUTPUT_LIMIT = "MODEL_OUTPUT_LIMIT"

/** 回复被服务商拦截失败码。 */
internal const val CODE_CONTENT_FILTER = "MODEL_CONTENT_FILTER"

/** 运行异常失败码。 */
internal const val CODE_RUN_FAILED = "AGENT_RUN_FAILED"

/** 工具未发布原因码。 */
internal const val CODE_TOOL_UNAVAILABLE = "TOOL_NOT_AVAILABLE"

/** 工具执行异常原因码。 */
internal const val CODE_TOOL_ERROR = "TOOL_ERROR"

/** 工具被用户拒绝原因码。 */
internal const val CODE_TOOL_REJECTED = "TOOL_REJECTED"

/** 工具参数被截断原因码。 */
internal const val CODE_TRUNCATED_TOOL_CALL = "TRUNCATED_TOOL_CALL"

/** 结束状态不符的工具调用原因码。 */
internal const val CODE_UNEXPECTED_TOOL_CALL = "UNEXPECTED_TOOL_CALL"

/** 每毫秒纳秒数，用于把单调时钟差值换算为毫秒。 */
internal const val NANOS_PER_MILLI = 1_000_000L
