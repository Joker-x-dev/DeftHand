package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 文件工具结果载荷的共用字段。
 *
 * 统一写入工具名、请求环境与生效身份，并把文件元信息转换为对外载荷，保证读取、写入、替换与列举的结果结构一致。
 *
 * @author Joker.X
 */

/**
 * 追加结果共用字段。
 *
 * @param tool 工具名
 * @param environment 请求环境标识
 * @param identity 请求执行身份
 * @author Joker.X
 */
internal fun JsonObjectBuilder.base(
    tool: String,
    environment: String,
    identity: String?,
) {
    put("tool", tool)
    put("environment", environment)
    put("identity", AgentFileToolEnvironment.EFFECTIVE_IDENTITY)
    if (!identity.isNullOrBlank() && identity != AgentFileToolEnvironment.EFFECTIVE_IDENTITY) {
        put("requested_identity", identity)
    }
}

/**
 * 转换元信息为结果载荷。
 *
 * @return 元信息载荷
 * @author Joker.X
 */
internal fun AgentFileStat.toJson(): JsonObject = buildJsonObject {
    put("path", path)
    put("name", name)
    put("kind", kind.wireName)
    put("size_bytes", sizeBytes)
    put("revision", revision)
    put("modified_at_ms", modifiedAtMillis)
}
