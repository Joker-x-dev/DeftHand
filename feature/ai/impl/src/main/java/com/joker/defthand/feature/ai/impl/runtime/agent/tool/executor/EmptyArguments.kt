package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable

/**
 * 无参数工具的参数类型。
 *
 * 供不声明参数的工具有统一的 Schema 解码入口：仍拒绝 Schema 未声明的字段，
 * 保持与其它工具一致的参数校验。
 *
 * @author Joker.X
 */
@Serializable
internal class EmptyArguments
