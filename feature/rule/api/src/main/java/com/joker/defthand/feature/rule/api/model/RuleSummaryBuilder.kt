package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsCategoryConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGlobalGroupConfigEntity
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.AppRule
import com.joker.defthand.feature.rule.api.model.GlobalRule
import com.joker.defthand.feature.rule.api.model.ResolvedAppGroup
import com.joker.defthand.feature.rule.api.model.ResolvedGlobalGroup
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGroupConfig
import com.joker.defthand.feature.rule.api.model.RuleUsedSubsEntry
import com.joker.defthand.feature.rule.api.model.RuleGroupPolicy
import com.joker.defthand.feature.rule.api.model.launcherAppId

/**
 * 规则汇总构建器。
 *
 * 把启用订阅中的规则组解析为可执行规则，并叠加应用、类别与规则组三级用户配置。
 * 解析结果按应用分组，便于引擎在顶层应用变化时直接取用。
 *
 * @author Joker.X
 */
object RuleSummaryBuilder {

    /**
     * 构建规则汇总。
     *
     * @param subscriptions 参与匹配的订阅列表
     * @param appInfoById 当前安装的应用信息，键为包名
     * @param appConfigs 应用级启用配置
     * @param groupConfigs 规则组级配置，包含应用与全局两类
     * @param categoryConfigs 类别级配置
     * @param launcherAppId 桌面应用包名，用于计算全局规则组对桌面的适用数量
     * @return 规则汇总
     * @author Joker.X
     */
    fun build(
        subscriptions: List<RuleUsedSubsEntry>,
        appInfoById: Map<String, AppInfo>,
        appConfigs: List<RuleSubsAppConfigEntity>,
        groupConfigs: List<RuleSubsGroupConfig>,
        categoryConfigs: List<RuleSubsCategoryConfigEntity>,
        launcherAppId: String = "",
    ): RuleSummary {
        val appConfigByKey = appConfigs.associateBy { it.subsId to it.appId }
        val globalConfigByKey = groupConfigs
            .filterIsInstance<RuleSubsGlobalGroupConfigEntity>()
            .associateBy { it.subsId to it.groupKey }
        val appGroupConfigByKey = groupConfigs
            .filterIsInstance<RuleSubsAppGroupConfigEntity>()
            .associateBy { Triple(it.subsId, it.appId, it.groupKey) }
        val categoryConfigByKey = categoryConfigs.associateBy { it.subsId to it.categoryKey }
        val appRules = HashMap<String, MutableList<AppRule>>()
        val appGroups = HashMap<String, List<RawSubscription.RawAppGroup>>()
        val appAllGroups = HashMap<String, List<ResolvedAppGroup>>()
        val globalRules = mutableListOf<GlobalRule>()
        val globalGroups = mutableListOf<ResolvedGlobalGroup>()

        subscriptions.forEach { (subsItem, subscription) ->
            val groupToRules = mutableMapOf<RawSubscription.RawGlobalGroup, List<GlobalRule>>()
            subscription.globalGroups.filter { group ->
                (globalConfigByKey[subsItem.id to group.key]?.enable ?: group.enable ?: true) &&
                    group.valid
            }.forEach { group ->
                val resolvedGroup = ResolvedGlobalGroup(
                    group = group,
                    subscription = subscription,
                    subsItem = subsItem,
                    config = globalConfigByKey[subsItem.id to group.key],
                )
                globalGroups.add(resolvedGroup)
                val rules = group.rules.map { rule -> GlobalRule(rule, resolvedGroup, appInfoById) }
                groupToRules[group] = rules
                globalRules.addAll(rules)
            }
            groupToRules.values.flatten().forEach { it.bindGroupRules(groupToRules) }

            subscription.apps.filter { app ->
                app.groups.isNotEmpty() &&
                    (appConfigByKey[subsItem.id to app.id]?.enable ?: appInfoById.containsKey(app.id))
            }.forEach { app ->
                val enabledGroups = mutableListOf<RawSubscription.RawAppGroup>()
                val appGroupToRules = mutableMapOf<RawSubscription.RawAppGroup, List<AppRule>>()
                val resolvedGroups = app.groups.map { group ->
                    val config = appGroupConfigByKey[Triple(subsItem.id, app.id, group.key)]
                    val category = subscription.getCategory(group.name)
                    val categoryConfig = category?.let { categoryConfigByKey[subsItem.id to it.key] }
                    ResolvedAppGroup(
                        group = group,
                        subscription = subscription,
                        subsItem = subsItem,
                        config = config,
                        app = app,
                        enable = RuleGroupPolicy.getGroupEnabled(
                            group = group,
                            configEnable = config?.enable,
                            category = category,
                            categoryConfigEnable = categoryConfig?.enable,
                        ),
                    )
                }
                appAllGroups[app.id] = appAllGroups[app.id].orEmpty() + resolvedGroups
                resolvedGroups.filter { it.enable }.forEach { resolvedGroup ->
                    enabledGroups.add(resolvedGroup.group)
                    val rules = resolvedGroup.group.rules.map { rule ->
                        AppRule(rule, resolvedGroup, appInfoById[app.id])
                    }.filter { it.enable }
                    appGroupToRules[resolvedGroup.group] = rules
                    if (rules.isNotEmpty()) {
                        appRules.getOrPut(app.id, ::mutableListOf).addAll(rules)
                    }
                }
                if (enabledGroups.isNotEmpty()) {
                    appGroups[app.id] = enabledGroups
                }
                appGroupToRules.values.flatten().forEach { it.bindGroupRules(appGroupToRules) }
            }
        }
        val systemAppIds = appInfoById.values.filter { it.isSystem }.mapTo(hashSetOf()) { it.id }
        // 全局规则组可作用于任意应用，按应用统计适用数量，供应用列表展示
        val globalCounts = if (globalGroups.isEmpty()) {
            emptyMap()
        } else {
            appInfoById.mapValues { (appId, _) ->
                globalGroups.count { resolved ->
                    RuleGroupPolicy.getGlobalGroupChecked(
                        subscription = resolved.subscription,
                        excludeData = resolved.excludeData,
                        group = resolved.group,
                        appId = appId,
                        launcherAppId = launcherAppId,
                        systemAppIds = systemAppIds,
                    ) == true
                }
            }
        }
        return RuleSummary(
            appIdToGlobalGroupCount = globalCounts,
            globalRules = globalRules,
            globalGroups = globalGroups,
            appIdToRules = appRules,
            appIdToGroups = appGroups,
            appIdToAllGroups = appAllGroups,
        )
    }
}
