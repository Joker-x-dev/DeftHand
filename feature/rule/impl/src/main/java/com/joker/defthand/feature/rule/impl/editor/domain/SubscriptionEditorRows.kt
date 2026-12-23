package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import com.joker.defthand.feature.rule.impl.editor.state.InstalledAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorAppRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorCategoryRow
import com.joker.defthand.feature.rule.impl.editor.state.RuleEditorGroupRow

/**
 * 订阅编辑页列表行映射。
 *
 * 纯函数映射与列表派生分离，便于按数据来源缓存并在大订阅样本上验证。
 *
 * @author Joker.X
 */
object SubscriptionEditorRows {

    /**
     * 将全局规则组映射为列表行。
     *
     * @param groups 全局规则组列表
     * @return 全局规则组行列表
     * @author Joker.X
     */
    fun globalGroups(groups: List<RawSubscription.RawGlobalGroup>): List<RuleEditorGroupRow> =
        groups.map { group ->
            RuleEditorGroupRow(
                scope = RuleGroupScope.Global,
                appId = null,
                groupKey = group.key,
                name = group.name,
                desc = group.desc,
                ruleCount = group.rules.size,
                valid = group.valid,
            )
        }

    /**
     * 将应用及其规则组映射为列表行，应用名称来自本机已安装应用信息。
     *
     * @param apps 应用列表
     * @param appInfoMap 应用包名到本机应用信息的映射
     * @return 应用行列表
     * @author Joker.X
     */
    fun apps(
        apps: List<RawSubscription.RawApp>,
        appInfoMap: Map<String, AppInfo>,
    ): List<RuleEditorAppRow> = apps.map { app ->
        RuleEditorAppRow(
            appId = app.id,
            appName = appInfoMap[app.id]?.name,
            groups = app.groups.map { group ->
                RuleEditorGroupRow(
                    scope = RuleGroupScope.App,
                    appId = app.id,
                    groupKey = group.key,
                    name = group.name,
                    desc = group.desc,
                    ruleCount = group.rules.size,
                    valid = group.valid,
                )
            },
        )
    }

    /**
     * 将类别草稿映射为列表行并统计归属规模。
     *
     * 规则组按名称前缀归属类别，单遍扫描应用与规则组，避免按类别重复遍历全部规则组。
     *
     * @param categories 类别草稿列表
     * @param apps 应用列表
     * @return 类别行列表
     * @author Joker.X
     */
    fun categories(
        categories: List<CategoryDraft>,
        apps: List<RawSubscription.RawApp>,
    ): List<RuleEditorCategoryRow> {
        if (categories.isEmpty()) return emptyList()
        val groupCounts = IntArray(categories.size)
        val appCounts = IntArray(categories.size)
        apps.forEach { app ->
            val matchedCategories = BooleanArray(categories.size)
            app.groups.forEach { group ->
                categories.forEachIndexed { index, category ->
                    if (category.name.isNotEmpty() && group.name.startsWith(category.name)) {
                        groupCounts[index]++
                        matchedCategories[index] = true
                    }
                }
            }
            matchedCategories.forEachIndexed { index, matched ->
                if (matched) appCounts[index]++
            }
        }
        return categories.mapIndexed { index, category ->
            RuleEditorCategoryRow(
                key = category.key?.trim()?.toIntOrNull() ?: -1,
                name = category.name,
                desc = category.desc,
                groupCount = groupCounts[index],
                appCount = appCounts[index],
            )
        }
    }

    /**
     * 将本机已安装应用映射为可选应用行，按应用名称排序。
     *
     * @param appInfoMap 应用包名到本机应用信息的映射
     * @return 已安装应用行列表
     * @author Joker.X
     */
    fun installedApps(appInfoMap: Map<String, AppInfo>): List<InstalledAppRow> =
        appInfoMap.values.sortedBy { it.name }.map { InstalledAppRow(it.id, it.name) }

    /**
     * 统计规则组总数。
     *
     * @param globalGroups 全局规则组列表
     * @param apps 应用列表
     * @return 全局与应用规则组总数
     * @author Joker.X
     */
    fun groupCount(
        globalGroups: List<RawSubscription.RawGlobalGroup>,
        apps: List<RawSubscription.RawApp>,
    ): Int = globalGroups.size + apps.sumOf { it.groups.size }

    /**
     * 统计规则总数。
     *
     * @param globalGroups 全局规则组列表
     * @param apps 应用列表
     * @return 全局与应用规则总数
     * @author Joker.X
     */
    fun ruleCount(
        globalGroups: List<RawSubscription.RawGlobalGroup>,
        apps: List<RawSubscription.RawApp>,
    ): Int = globalGroups.sumOf { it.rules.size } +
        apps.sumOf { app -> app.groups.sumOf { it.rules.size } }
}