package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put

/**
 * release_gui 工具执行器。
 *
 * 结束当前手机操作阶段并释放 GUI 操作权，语义分两层：本运行内失效观察快照，使旧节点与坐标不可再用；
 * 跨会话的操作权仲裁依赖运行协调器与 GUI 控制权租约，该机制尚未接通，本执行器只完成前者，
 * 因此结果中的 `gui_control` 表示本运行已退出手机操作阶段，不代表其他会话的操作权已经恢复。
 *
 * 没有持有操作权时同样返回成功，与模型侧“纯思考、网页、Shell 或文件工作不需要继续占用手机”的
 * 调用习惯一致，避免模型因误判状态而反复重试。
 *
 * @param observations 观察快照仓库
 * @author Joker.X
 */
internal class ReleaseGuiToolHandler(
    private val observations: AgentToolObservationStore,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 执行 GUI 操作权释放。
     *
     * @param arguments 无参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome {
        val released = observations.latest() != null
        observations.clear()
        return AgentToolOutcome.success {
            put("released", released)
            put("gui_control", GUI_CONTROL_RELEASED)
            put("note", NOTE_RELEASED)
        }
    }

    /** 工具名与结果说明。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "release_gui"

        /** 本运行退出手机操作阶段的状态值。 */
        const val GUI_CONTROL_RELEASED = "released"

        /** 释放后的结果说明。 */
        const val NOTE_RELEASED = "旧观察、节点与坐标已失效；再次操作前先调用 observe_screen。"
    }
}
