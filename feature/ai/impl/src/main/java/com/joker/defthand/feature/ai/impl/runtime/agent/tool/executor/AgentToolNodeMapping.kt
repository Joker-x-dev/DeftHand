package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.perception.ScreenElement
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 感知元素到工具节点的映射。
 *
 * 只搬运执行层需要的字段，屏蔽 Android 图形类型，使快照与执行器在 JVM 单元测试中可构造。
 * 观察类工具写入 [AgentToolObservationStore] 时必须使用同一映射，节点指纹才能与执行期采集一致。
 *
 * @return 工具节点
 * @author Joker.X
 */
internal fun ScreenElement.toToolNode(): AgentToolNode = AgentToolNode(
    index = index,
    text = text,
    desc = desc,
    bounds = AgentToolBounds(
        left = bounds.left,
        top = bounds.top,
        right = bounds.right,
        bottom = bounds.bottom,
    ),
    clickable = clickable,
    editable = editable,
    secret = secret,
    resourceId = resourceId,
    className = className,
    hint = hint,
    focused = focused,
    states = states,
    error = error,
)
