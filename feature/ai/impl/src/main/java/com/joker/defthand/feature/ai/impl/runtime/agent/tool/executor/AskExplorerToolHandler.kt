package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentScreenObservationContract
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * ask_explorer 工具参数。
 *
 * @param query 界面文字、控件描述或资源标识关键词
 * @author Joker.X
 */
@Serializable
internal data class AskExplorerArguments(
    val query: String,
)

/**
 * 按关键词重新采集屏幕并定位候选节点。
 *
 * 与 observe_screen 的区别：本工具只返回匹配关键词的候选，不把整棵节点树再次塞给模型；
 * 匹配范围包含节点文本、内容描述、资源 ID 与提示文字。采集结果仍写入观察快照，
 * 因此返回的 observation_id 与 index 可以直接交给 tap_element / scroll_element。
 *
 * @param source 屏幕观察数据来源
 * @param observations 观察快照仓库
 * @author Joker.X
 */
internal class AskExplorerToolHandler(
    private val source: AgentScreenObservationSource,
    private val observations: AgentToolObservationStore,
) : AgentToolHandler<AskExplorerArguments>(
    name = NAME,
    argumentsSerializer = AskExplorerArguments.serializer(),
) {

    /**
     * 执行关键词查找。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: AskExplorerArguments): AgentToolOutcome {
        val query = arguments.query.trim()
        if (query.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "query 不能为空，请填写要查找的界面文字或控件描述。",
            )
        }
        if (!source.accessibilityConnected()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
                message = "无障碍服务未连接，无法重新采集屏幕。",
            )
        }
        val capture = when (
            val result = source.capture(
                AgentScreenObservationRequest(
                    includeScreenshot = false,
                    includeUiTree = true,
                    maxNodes = AgentScreenObservationContract.MAX_MAX_NODES,
                    forceUiTree = true,
                ),
            )
        ) {
            AgentScreenCapture.AccessibilityUnavailable -> return AgentToolOutcome.failure(
                AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
                "无障碍服务未连接，无法重新采集屏幕。",
            )
            AgentScreenCapture.WindowUnreadable -> return AgentToolOutcome.failure(
                AgentToolErrorCodes.ACCESSIBILITY_PERMISSION_DENIED,
                "当前窗口不可读，请确认目标应用可见。",
            )
            AgentScreenCapture.CaptureFailed -> return AgentToolOutcome.failure(
                AgentToolErrorCodes.SCREEN_CAPTURE_FAILED,
                "屏幕采集失败，请稍后重试。",
            )
            is AgentScreenCapture.Captured -> result
        }
        if (capture.nodes.isEmpty()) {
            observations.clear()
            return AgentToolOutcome.failure(
                AgentToolErrorCodes.NO_SCREEN_ELEMENTS,
                "当前界面没有可定位的节点，尝试开启截图或改用坐标。",
            )
        }
        val observation = observations.record(
            nodes = capture.nodes,
            screenshotSize = capture.screenshotSize,
            fingerprintNodes = capture.fingerprintNodes,
        )
        val candidates = capture.nodes.filter { node -> node.matches(query) }
            .take(MAX_CANDIDATES)
        return AgentToolOutcome.success {
            put("observation_id", observation.id)
            put("query", query)
            put("package_name", capture.packageName)
            put("candidate_count", candidates.size)
            put("candidates", buildJsonArray {
                candidates.forEach { node ->
                    add(
                        kotlinx.serialization.json.buildJsonObject {
                            put("index", node.index)
                            put("label", node.label.take(MAX_LABEL_CHARS))
                            put("clickable", node.clickable)
                            put("editable", node.editable)
                            node.resourceId?.let { id -> put("resource_id", id.take(MAX_LABEL_CHARS)) }
                        },
                    )
                }
            })
        }
    }

    /**
     * 判断节点是否匹配关键词。
     *
     * @param query 关键词
     * @return 任一可读字段命中时为 true
     * @author Joker.X
     */
    private fun AgentToolNode.matches(query: String): Boolean =
        listOfNotNull(text, desc, resourceId, hint).any { value ->
            value.contains(query, ignoreCase = true)
        }

    /** 工具名与结果上限。 */
    companion object {

        /** 工具名。 */
        const val NAME = "ask_explorer"

        /** 最大候选数量。 */
        private const val MAX_CANDIDATES = 20

        /** 标签最大字符数。 */
        private const val MAX_LABEL_CHARS = 160
    }
}
