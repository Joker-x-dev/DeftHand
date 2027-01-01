package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 按 Markdown 一级标题定位当前作用域内的记忆，旧文档无需重写。
 * @property id 工具协议名称
 * @property heading 区段起始标记
 */
@Serializable
internal enum class MemorySection(val id: String, val heading: String) {
    /** 每轮可见的稳定偏好。 */
    @SerialName("core") CORE("core", "# 核心记忆"),
    /** 短期工作目标。 */
    @SerialName("focus") FOCUS("focus", "# 当前重点"),
    /** 协作风格与沟通约定。 */
    @SerialName("rapport") RAPPORT("rapport", "# 互动偏好"),
    /** 长期记录及未分类的历史内容。 */
    @SerialName("memory") MEMORY("memory", "# 长期记忆"),
    /** 阶段性摘要。 */
    @SerialName("briefs") BRIEFS("briefs", "# 阶段摘要");

    /**
     * 标记归属行，保留全文行号与重复区段。
     * @param lines 原文行
     * @return 与原文等长的行归属表
     */
    fun membership(lines: List<String>): BooleanArray {
        var current = MEMORY
        return BooleanArray(lines.size) { index ->
            val line = lines[index].trimEnd()
            if (line.startsWith("# ")) current = entries.firstOrNull { it.heading == line } ?: MEMORY
            current == this
        }
    }
}
