package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 文件工具执行失败。
 *
 * 工具执行器把失败转换为稳定的原因码与面向模型的说明，[extra] 用于补充模型处置所需的
 * 结构化字段，例如精确替换的命中数量。文件路径与文件内容只进入返回结果，不写入日志。
 *
 * @param code 稳定的失败原因码，取值见 [AgentToolErrorCodes]
 * @param message 面向模型的失败说明
 * @param extra 随失败结果回填的附加字段
 * @param cause 底层异常，仅用于诊断，不进入结果
 * @author Joker.X
 */
internal class AgentFileToolException(
    val code: String,
    message: String,
    val extra: JsonObject = JsonObject(emptyMap()),
    cause: Throwable? = null,
) : Exception(message, cause)
