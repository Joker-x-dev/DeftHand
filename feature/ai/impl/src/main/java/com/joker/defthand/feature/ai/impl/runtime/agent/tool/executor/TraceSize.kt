package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** @return 录制回放所需的执行屏幕尺寸 */
internal fun AgentToolSize.traceSize() = buildJsonObject {
    put("width", width)
    put("height", height)
}
