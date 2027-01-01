package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/** 结构化记忆支持的主文档。 */
internal enum class MindVolume { FOCUS, MEMORY, RAPPORT }

/**
 * 文档行号或原文校验失败。
 * @property code 可供调用方识别的错误码
 * @param message 错误说明
 */
internal class MindVaultException(val code: String, message: String) : IllegalArgumentException(message)
