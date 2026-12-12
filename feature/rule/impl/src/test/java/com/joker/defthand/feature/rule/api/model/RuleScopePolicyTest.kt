package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.ExcludeData
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 规则作用范围判定测试。
 *
 * 覆盖全局规则的应用例外、规则自带排除界面、用户排除配置与版本匹配回退，
 * 这些判定同时驱动执行期匹配与设置页开关显示，任一侧改动都必须保持一致。
 *
 * @author Joker.X
 */
class RuleScopePolicyTest {

    private val empty = ExcludeData(emptyMap(), emptySet())
    private val info = AppInfo(
        id = "app.id",
        name = "App",
        versionCode = 10,
        versionName = "1.0",
        isSystem = false,
        mtime = 1L,
        hidden = false,
    )

    /** 应用例外的生效界面按前缀匹配，排除界面优先，且规则自带排除对用户强制包含同样生效。 */
    @Test
    fun globalAppScopeFiltersByPagePrefixAndBuiltinExclusionWins() {
        val scope = GlobalAppScope(
            enabled = true,
            included = listOf("app.id.Allowed"),
            excluded = listOf("app.id.Allowed.Blocked"),
        )
        fun matches(activity: String?, exclude: ExcludeData = empty) =
            RuleScopePolicy.matchGlobalActivity(scope, false, "app.id", activity, false, exclude)

        assertTrue(matches("app.id.Allowed.Child"))
        assertFalse(matches("app.id.All"))
        assertFalse(matches("app.id.Allowed.Blocked.Child"))
        assertTrue(matches(null))
        val include = ExcludeData(mapOf("app.id" to false), emptySet())
        assertTrue(matches("app.id.Other", include))
        assertFalse(matches("app.id.Allowed.Blocked.Child", include))
        assertFalse(
            RuleScopePolicy.matchGlobalActivity(scope.copy(enabled = false), true, "app.id", null, false, include),
        )
        assertFalse(RuleScopePolicy.matchGlobalActivity(scope, true, "app.id", null, true, include))
    }

    /** 用户按页面排除时使用精确界面名，子界面不受影响。 */
    @Test
    fun personalGlobalPageEntriesAreExact() {
        val exclude = ExcludeData(emptyMap(), setOf("app.id" to "app.id.Page"))
        assertFalse(RuleScopePolicy.matchGlobalActivity(null, true, "app.id", "app.id.Page", false, exclude))
        assertTrue(
            RuleScopePolicy.matchGlobalActivity(null, true, "app.id", "app.id.Page.Child", false, exclude),
        )
    }

    /** 用户排除的应用直接不生效，强制包含的应用直接生效。 */
    @Test
    fun userExcludeAndIncludeOverrideDefaultScope() {
        val excluded = ExcludeData(mapOf("app.id" to true), emptySet())
        assertFalse(RuleScopePolicy.matchGlobalActivity(null, true, "app.id", null, false, excluded))
        val included = ExcludeData(mapOf("app.id" to false), emptySet())
        assertTrue(RuleScopePolicy.matchGlobalActivity(null, false, "app.id", null, false, included))
    }

    /** 相对界面名补成全限定类名，全限定类名原样保留。 */
    @Test
    fun fixActivitiesFillsRelativeNamesOnly() {
        assertEquals(
            listOf("app.id.MainActivity", "app.id.ui.DetailActivity"),
            RuleScopePolicy.fixActivities("app.id", listOf(".MainActivity", "app.id.ui.DetailActivity")),
        )
        assertEquals(emptyList(), RuleScopePolicy.fixActivities("app.id", null))
    }

    /** 版本匹配器规则级优先，规则级未声明时回退到规则组级。 */
    @Test
    fun appVersionMatcherPrefersRuleThenFallsBackToGroup() {
        val subscription = RawSubscription.parse(
            """
            {
              id: -2, name: 'Test', version: 0,
              apps: [{ id: 'app.id', groups: [
                {
                  key: 1, name: 'Group', versionCode: { minimum: 5 },
                  rules: [
                    { key: 1, matches: '[text="Ad"]' },
                    { key: 2, matches: '[text="Ad"]', versionCode: { minimum: 100 } }
                  ]
                }
              ]}]
            }
            """,
        )
        val group = subscription.apps.single().groups.single()

        // 规则级未声明版本时回退到规则组级：安装版本 10 命中 minimum 5
        assertTrue(RuleScopePolicy.appVersionMatches(group, group.rules[0], info))
        // 规则级声明 minimum 100 时不命中
        assertFalse(RuleScopePolicy.appVersionMatches(group, group.rules[1], info))
        // 应用未安装时不做版本判断
        assertTrue(RuleScopePolicy.appVersionMatches(group, group.rules[1], null))
    }

    /** 应用例外未显式声明 enable 时按版本匹配器决定。 */
    @Test
    fun globalAppEnabledFallsBackToVersionMatcher() {
        val matched = RawSubscription.RawGlobalApp(
            id = "app.id",
            enable = null,
            activityIds = null,
            excludeActivityIds = null,
            versionCode = RawSubscription.IntegerMatcher(minimum = 5),
            versionName = null,
        )
        assertTrue(RuleScopePolicy.globalAppEnabled(matched, info))
        val mismatched = matched.copy(versionCode = RawSubscription.IntegerMatcher(minimum = 100))
        assertFalse(RuleScopePolicy.globalAppEnabled(mismatched, info))
        assertFalse(RuleScopePolicy.globalAppEnabled(matched.copy(enable = false), info))
    }
}
