package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 文本匹配方式。
 *
 * 取值与 wait_for_text 的 match 枚举一致。
 *
 * @author Joker.X
 */
@Serializable
internal enum class AgentTextMatch {

    /** 包含目标文本。 */
    @SerialName("contains")
    CONTAINS,

    /** 与目标文本完全一致。 */
    @SerialName("exact")
    EXACT,

    /** 以目标文本开头。 */
    @SerialName("prefix")
    PREFIX,

    /** 按正则匹配。 */
    @SerialName("regex")
    REGEX,
}

/**
 * 文本匹配器。
 *
 * 把匹配方式的判定与正则编译错误集中在一处，使等待类工具只负责轮询与超时。
 *
 * @author Joker.X
 */
internal object AgentTextMatcher {

    /**
     * 编译正则匹配式。
     *
     * @param pattern 正则文本
     * @return 编译结果，语法非法时为 null
     * @author Joker.X
     */
    fun compile(pattern: String): Regex? = runCatching { Regex(pattern) }.getOrNull()

    /**
     * 判断候选文本是否命中匹配条件。
     *
     * @param candidate 候选文本
     * @param query 目标文本
     * @param mode 匹配方式
     * @param regex 已编译的正则，匹配方式为 regex 时必需
     * @return 命中时为 true
     * @author Joker.X
     */
    fun matches(
        candidate: String,
        query: String,
        mode: AgentTextMatch,
        regex: Regex? = null,
    ): Boolean {
        if (candidate.isEmpty()) return false
        return when (mode) {
            AgentTextMatch.CONTAINS -> candidate.contains(query)
            AgentTextMatch.EXACT -> candidate == query
            AgentTextMatch.PREFIX -> candidate.startsWith(query)
            AgentTextMatch.REGEX -> regex?.containsMatchIn(candidate) ?: false
        }
    }
}
