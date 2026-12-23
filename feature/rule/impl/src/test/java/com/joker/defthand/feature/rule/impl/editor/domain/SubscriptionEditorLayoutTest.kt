package com.joker.defthand.feature.rule.impl.editor.domain

import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.CategoryDraft
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes.RuleGroupScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 订阅编辑页字段定位与列表映射测试。
 *
 * 覆盖四个标签页的首错定位、列表条目稳定键，以及 681 应用 / 1431 规则组规模下的行映射与统计。
 *
 * @author Joker.X
 */
class SubscriptionEditorLayoutTest {

    @Test
    fun firstErrorFieldFollowsEnumDisplayOrder() {
        val errors = linkedMapOf(
            SubscriptionEditorField.CATEGORIES to "类别键重复",
            SubscriptionEditorField.VERSION to "版本号不是整数",
            SubscriptionEditorField.APPS to "应用错误",
        )

        assertEquals(SubscriptionEditorField.VERSION, SubscriptionEditorLayout.firstErrorField(errors))
        assertNull(SubscriptionEditorLayout.firstErrorField(emptyMap()))
    }

    @Test
    fun focusTargetsMapToTheirTabsAndStartItems() {
        assertEquals(
            SubscriptionEditorFocusTarget(RuleEditorTab.Info, 1, SubscriptionEditorLayout.INFO_NAME_KEY),
            SubscriptionEditorLayout.focusTarget(SubscriptionEditorField.NAME),
        )
        assertEquals(
            SubscriptionEditorFocusTarget(RuleEditorTab.Info, 2, SubscriptionEditorLayout.INFO_VERSION_KEY),
            SubscriptionEditorLayout.focusTarget(SubscriptionEditorField.VERSION),
        )
        assertEquals(
            SubscriptionEditorFocusTarget(RuleEditorTab.Category, 0, SubscriptionEditorLayout.CATEGORY_FEEDBACK_KEY),
            SubscriptionEditorLayout.focusTarget(SubscriptionEditorField.CATEGORIES),
        )
        assertEquals(
            SubscriptionEditorFocusTarget(RuleEditorTab.Global, 0, SubscriptionEditorLayout.GLOBAL_LIST_KEY),
            SubscriptionEditorLayout.focusTarget(SubscriptionEditorField.GLOBAL_GROUPS),
        )
        assertEquals(
            SubscriptionEditorFocusTarget(RuleEditorTab.App, 0, SubscriptionEditorLayout.APP_LIST_KEY),
            SubscriptionEditorLayout.focusTarget(SubscriptionEditorField.APPS),
        )
    }

    @Test
    fun largeSubscriptionRowsMapLazilyWithStableKeys() {
        val appCount = 681
        val extraGroups = 69
        val categories = listOf(
            CategoryDraft(key = "0", name = "开屏广告"),
            CategoryDraft(key = "1", name = "更新提示"),
            CategoryDraft(key = "6", name = "局部广告"),
        )
        val apps = List(appCount) { appIndex ->
            val groups = buildList {
                add(group(key = appIndex * 10, name = "开屏广告-应用$appIndex"))
                add(group(key = appIndex * 10 + 1, name = "更新提示-应用$appIndex"))
                if (appIndex < extraGroups) {
                    add(group(key = appIndex * 10 + 2, name = "局部广告-应用$appIndex"))
                }
            }
            RawSubscription.RawApp(
                id = "com.example.app$appIndex",
                name = "应用$appIndex",
                groups = groups,
            )
        }
        val globalGroups = List(2) { index ->
            RawSubscription.RawGlobalGroup(
                key = index,
                name = "全局组$index",
                desc = "说明$index",
                rules = listOf(globalRule(index)),
            )
        }
        val appInfoMap = apps.associate { app ->
            app.id to AppInfo(
                id = app.id,
                name = app.name.orEmpty(),
                versionCode = 1,
                versionName = null,
                isSystem = false,
                mtime = 0L,
                hidden = false,
            )
        }

        val appRows = SubscriptionEditorRows.apps(apps, appInfoMap)
        assertEquals(appCount, appRows.size)
        assertEquals(1431, appRows.sumOf { it.groups.size }, "规则组总数为 681 × 2 + 69")
        assertEquals(appCount, appRows.map { it.appId }.toSet().size, "应用行键唯一")
        val appKeys = appRows.mapIndexed { index, row -> SubscriptionEditorLayout.appKey(index, row.appId) }
        assertEquals(appCount, appKeys.toSet().size, "应用列表稳定键唯一")
        val groupKeys = appRows.flatMap { row ->
            row.groups.mapIndexed { index, group ->
                SubscriptionEditorLayout.groupKey(index, group.scope.name, row.appId, group.groupKey)
            }
        }
        assertEquals(1431, groupKeys.toSet().size, "应用规则组稳定键唯一")
        assertEquals("应用10", appRows[10].appName)
        assertEquals(RuleGroupScope.App, appRows[10].groups[0].scope)
        assertEquals("com.example.app10", appRows[10].groups[0].appId)

        val globalRows = SubscriptionEditorRows.globalGroups(globalGroups)
        assertEquals(2, globalRows.size)
        assertEquals(RuleGroupScope.Global, globalRows[0].scope)
        assertEquals("说明1", globalRows[1].desc)
        assertEquals(1, globalRows[1].ruleCount)

        val categoryRows = SubscriptionEditorRows.categories(categories, apps)
        assertEquals(3, categoryRows.size)
        assertEquals(681 to 681, categoryRows[0].groupCount to categoryRows[0].appCount)
        assertEquals(681 to 681, categoryRows[1].groupCount to categoryRows[1].appCount)
        assertEquals(69 to 69, categoryRows[2].groupCount to categoryRows[2].appCount)
        assertEquals(listOf(0, 1, 6), categoryRows.map { it.key })

        val installed = SubscriptionEditorRows.installedApps(appInfoMap)
        assertEquals(appCount, installed.size)
        assertEquals(installed.map { it.name }.sorted(), installed.map { it.name }, "已安装应用按名称排序")

        assertEquals(1433, SubscriptionEditorRows.groupCount(globalGroups, apps))
        assertEquals(1433, SubscriptionEditorRows.ruleCount(globalGroups, apps))
    }

    private fun group(key: Int, name: String): RawSubscription.RawAppGroup =
        RawSubscription.RawAppGroup(
            key = key,
            name = name,
            rules = listOf(
                RawSubscription.RawAppRule(
                    key = key,
                    name = "规则$key",
                    matches = listOf("[text=\"a\"]"),
                ),
            ),
        )

    private fun globalRule(key: Int): RawSubscription.RawGlobalRule =
        RawSubscription.RawGlobalRule(
            key = key,
            name = "全局规则$key",
            matches = listOf("[text=\"a\"]"),
        )
}
