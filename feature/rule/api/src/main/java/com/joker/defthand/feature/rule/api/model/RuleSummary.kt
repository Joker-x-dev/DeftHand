package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.AppRule
import com.joker.defthand.feature.rule.api.model.GlobalRule
import com.joker.defthand.feature.rule.api.model.ResolvedAppGroup
import com.joker.defthand.feature.rule.api.model.ResolvedGlobalGroup

/**
 * 当前生效的全部规则汇总。
 *
 * 由启用订阅与用户配置构建，是规则引擎的只读输入快照。每当订阅或配置变化时整体替换，
 * 引擎以引用比较判断是否需要重建当前应用的规则集合。
 *
 * @param appIdToGlobalGroupCount 应用包名到适用于该应用的全局规则组数量的映射
 * @param globalRules 全部生效的全局规则
 * @param globalGroups 全部生效的全局规则组
 * @param appIdToRules 应用包名到生效应用规则的映射
 * @param appIdToGroups 应用包名到生效应用规则组的映射
 * @param appIdToAllGroups 应用包名到全部应用规则组的映射，包含未启用项，供页面展示
 * @author Joker.X
 */
data class RuleSummary(
    val appIdToGlobalGroupCount: Map<String, Int> = emptyMap(),
    val globalRules: List<GlobalRule> = emptyList(),
    val globalGroups: List<ResolvedGlobalGroup> = emptyList(),
    val appIdToRules: Map<String, List<AppRule>> = emptyMap(),
    val appIdToGroups: Map<String, List<RawSubscription.RawAppGroup>> = emptyMap(),
    val appIdToAllGroups: Map<String, List<ResolvedAppGroup>> = emptyMap(),
) {
    /** 生效的应用数量。 */
    val appSize = appIdToRules.keys.size

    /** 生效的应用规则组数量。 */
    val appGroupSize = appIdToGroups.values.sumOf { it.size }

    /** 标记为慢速的全局规则组。 */
    val slowGlobalGroups = globalRules
        .filter { it.isSlow }
        .distinctBy { it.group }
        .map { it.group to it }

    /** 标记为慢速的应用规则组。 */
    val slowAppGroups = appIdToRules.values
        .flatten()
        .filter { it.isSlow }
        .distinctBy { it.group }
        .map { it.group to it }

    /** 慢速规则组总数。 */
    val slowGroupCount = slowGlobalGroups.size + slowAppGroups.size
}
