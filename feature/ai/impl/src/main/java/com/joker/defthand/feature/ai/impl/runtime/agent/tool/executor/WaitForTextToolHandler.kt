package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * wait_for_text 工具参数。
 *
 * @param text 要等待出现的文本或描述
 * @param timeoutMs 最长等待时间，取值 500 到 60000
 * @param includeDesc 是否匹配内容描述
 * @param match 匹配方式
 * @author Joker.X
 */
@Serializable
internal data class WaitForTextArguments(
    val text: String,
    @SerialName("timeout_ms")
    val timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    @SerialName("include_desc")
    val includeDesc: Boolean = true,
    val match: AgentTextMatch = AgentTextMatch.CONTAINS,
) {

    /** 默认等待时间。 */
    companion object {

        /** 等待时间默认值（毫秒）。 */
        const val DEFAULT_TIMEOUT_MS = 10_000
    }
}

/**
 * 等待文本工具执行器。
 *
 * 按固定间隔采集当前界面节点并匹配文本，命中即返回节点编号；超时、通道不可用与正则语法错误
 * 分别返回稳定原因码，便于模型决定重试或换策略。
 *
 * @param gateway 动作执行接口
 * @param now 当前时刻读取入口，供轮询截止判定
 * @author Joker.X
 */
internal class WaitForTextToolHandler(
    private val gateway: AgentToolActionGateway,
    private val now: () -> Long = System::currentTimeMillis,
) : AgentToolHandler<WaitForTextArguments>(
    name = NAME,
    argumentsSerializer = WaitForTextArguments.serializer(),
) {

    /**
     * 执行等待文本。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: WaitForTextArguments): AgentToolOutcome {
        val query = arguments.text
        if (query.isBlank()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "等待文本不能为空白。",
            )
        }
        val regex = if (arguments.match == AgentTextMatch.REGEX) {
            AgentTextMatcher.compile(query)
                ?: return AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                    message = "match=regex 时 text 必须是合法正则表达式。",
                )
        } else {
            null
        }
        val timeout = arguments.timeoutMs.coerceIn(MIN_TIMEOUT_MS, MAX_TIMEOUT_MS)
        val started = now()
        val maxPolls = (timeout / POLL_INTERVAL_MILLIS + 1).toInt().coerceAtLeast(1)
        repeat(maxPolls) {
            val nodes = gateway.currentNodes()
                ?: return AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
                    message = "无障碍服务未连接或界面查询失败，无法等待文本。",
                )
            val matched = nodes.firstOrNull { node ->
                matchesNode(node, query, arguments.match, arguments.includeDesc, regex)
            }
            if (matched != null) {
                return AgentToolOutcome.success {
                    put("index", matched.index)
                    put("label", matched.label.take(MAX_LABEL_CHARS))
                    put("elapsed_ms", now() - started)
                }
            }
            if (now() - started >= timeout) {
                return timeoutResult(query, timeout, started)
            }
            gateway.pause(POLL_INTERVAL_MILLIS)
        }
        return timeoutResult(query, timeout, started)
    }

    /**
     * 判断节点是否命中等待条件。
     *
     * @param node 节点
     * @param query 目标文本
     * @param match 匹配方式
     * @param includeDesc 是否匹配内容描述
     * @param regex 已编译的正则
     * @return 命中时为 true
     * @author Joker.X
     */
    private fun matchesNode(
        node: AgentToolNode,
        query: String,
        match: AgentTextMatch,
        includeDesc: Boolean,
        regex: Regex?,
    ): Boolean {
        if (AgentTextMatcher.matches(node.text.orEmpty(), query, match, regex)) return true
        return includeDesc && AgentTextMatcher.matches(node.desc.orEmpty(), query, match, regex)
    }

    /**
     * 构造等待超时结果。
     *
     * @param query 目标文本
     * @param timeout 等待时间上限
     * @param started 等待开始时刻
     * @return 工具执行结果
     * @author Joker.X
     */
    private fun timeoutResult(
        query: String,
        timeout: Int,
        started: Long,
    ): AgentToolOutcome = AgentToolOutcome.failure(
        code = AgentToolErrorCodes.WAIT_TIMEOUT,
        message = "等待文本超时：" + query.take(MAX_LABEL_CHARS) + "，已等待 " +
            (now() - started) + " 毫秒（上限 " + timeout + " 毫秒）。",
    )

    /** 工具名与轮询参数。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "wait_for_text"

        /** 允许的最短等待时间（毫秒）。 */
        const val MIN_TIMEOUT_MS = 500

        /** 允许的最长等待时间（毫秒）。 */
        const val MAX_TIMEOUT_MS = 60_000

        /** 轮询间隔（毫秒）。 */
        const val POLL_INTERVAL_MILLIS = 150L

        /** 结果中节点名称的最大字符数。 */
        const val MAX_LABEL_CHARS = 120
    }
}
