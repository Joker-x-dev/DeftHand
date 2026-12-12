package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 设备工具结果装配。
 *
 * 读取失败统一返回状态不可用：调用方无法确认目标状态时不能让模型按「已是目标值」
 * 继续推理，也不能把失败伪装成成功。
 *
 * @author Joker.X
 */
internal object AgentDeviceToolSupport {

    /**
     * 构造无法读取目标状态的失败结果。
     *
     * @param target 目标名称
     * @param operation 操作名称
     * @return 失败结果
     * @author Joker.X
     */
    fun stateUnavailable(target: String, operation: String): AgentToolOutcome =
        AgentToolOutcome.failure(
            code = AgentToolErrorCodes.STATE_UNAVAILABLE,
            message = operation + "未执行：无法读取 " + target +
                " 的当前状态；确认设备支持该接口后重试，不要假设目标状态已生效。",
        ) {
            put("target", target)
        }
}
