package com.joker.defthand.feature.ai.api.model.subagent

import kotlinx.serialization.Serializable

/**
 * 子代理档案持久化集合。
 *
 * 内置档案由代码定义，持久化内容只保存用户自定义档案与内置档案的停用名单：内置档案的定义不会
 * 因为落库而重复或过期，读取时按名称合并即可。
 *
 * 读取后统一收敛：自定义档案按名称去重并丢弃不完整条目，停用名单只保留合法名称。
 *
 * @param customProfiles 用户自定义档案
 * @param disabledBuiltinNames 被用户停用的内置档案名
 * @author Joker.X
 */
@Serializable
data class SubagentProfileEntries(
    val customProfiles: List<SubagentProfile> = emptyList(),
    val disabledBuiltinNames: List<String> = emptyList(),
) {

    /**
     * 收敛取值。
     *
     * 自定义档案统一标记为非内置，按名称保留最后一条；停用名单去重排序，保证同一集合写出稳定的
     * JSON 文本。
     *
     * @return 收敛后的集合
     * @author Joker.X
     */
    fun normalized(): SubagentProfileEntries = copy(
        customProfiles = customProfiles
            .map { profile -> profile.normalized().copy(builtin = false) }
            .filter { profile -> profile.ready }
            .distinctBy { profile -> profile.name },
        disabledBuiltinNames = disabledBuiltinNames
            .map { name -> name.trim().lowercase() }
            .filter { name -> name.isNotEmpty() }
            .distinct()
            .sorted(),
    )
}
