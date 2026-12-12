package com.joker.defthand.feature.rule.impl.runtime.domain

import com.joker.defthand.core.model.entity.AppGroupOption
import com.joker.defthand.core.model.entity.AppSortOption
import com.joker.defthand.feature.rule.api.model.RuleAppRow

/**
 * 应用列表排序与筛选策略。
 *
 * 应用列表页与订阅详情「应用规则」标签页共用同一套排序、分组与白名单筛选，
 * 抽到此处保证两处展示的应用集合与顺序完全一致，并与 gkd 的选项一一对应。
 *
 * @author Joker.X
 */

/**
 * 判断应用行是否命中分组标记。
 *
 * @param flags 分组标记组合
 * @return 命中时返回 true
 * @author Joker.X
 */
fun RuleAppRow.matchesGroup(flags: Int): Boolean {
    val option = when {
        !installed -> AppGroupOption.UninstalledApp
        isSystem -> AppGroupOption.SystemApp
        else -> AppGroupOption.UserApp
    }
    return option.include(flags)
}

/**
 * 判断应用行是否命中搜索关键词。
 *
 * @param query 搜索关键词
 * @return 命中时返回 true
 * @author Joker.X
 */
fun RuleAppRow.matchesQuery(query: String): Boolean {
    if (query.isBlank()) return true
    return name.contains(query, ignoreCase = true) || appId.contains(query, ignoreCase = true)
}

/**
 * 按排序方式排列应用行。
 *
 * 按名称升序；按最近使用、最近触发按时间倒序，未记录过的应用排在最后。
 * 名称始终作为次级升序键，保证同值时顺序稳定。
 *
 * @param rows 应用行
 * @param sort 排序方式
 * @param recentVisits 最近使用时间
 * @param recentTriggered 最近触发时间
 * @return 排序后的列表
 * @author Joker.X
 */
fun sortAppRows(
    rows: List<RuleAppRow>,
    sort: AppSortOption,
    recentVisits: Map<String, Long>,
    recentTriggered: Map<String, Long>,
): List<RuleAppRow> {
    val primary = when (sort) {
        AppSortOption.ByAppName -> compareBy<RuleAppRow> { it.name }
        AppSortOption.ByUsedTime -> compareByDescending { recentVisits[it.appId] ?: 0L }
        AppSortOption.ByActionTime -> compareByDescending { recentTriggered[it.appId] ?: 0L }
    }
    return rows.sortedWith(primary.thenBy { it.name })
}

/**
 * 按分组、白名单、搜索与排序加工应用行。
 *
 * @param rows 原始应用行
 * @param groupFlags 分组标记
 * @param whiteListOnly 是否仅展示白名单应用
 * @param whiteList 白名单应用包名集合
 * @param query 搜索关键词
 * @param sort 排序方式
 * @param recentVisits 最近使用时间
 * @param recentTriggered 最近触发时间
 * @return 过滤并排序后的应用行
 * @author Joker.X
 */
fun applyAppListOptions(
    rows: List<RuleAppRow>,
    groupFlags: Int,
    whiteListOnly: Boolean,
    whiteList: Set<String>,
    query: String,
    sort: AppSortOption,
    recentVisits: Map<String, Long>,
    recentTriggered: Map<String, Long>,
): List<RuleAppRow> = rows
    .filter { row -> row.matchesGroup(groupFlags) }
    .filter { row -> !whiteListOnly || whiteList.contains(row.appId) }
    .filter { row -> row.matchesQuery(query) }
    .let { list -> sortAppRows(list, sort, recentVisits, recentTriggered) }
