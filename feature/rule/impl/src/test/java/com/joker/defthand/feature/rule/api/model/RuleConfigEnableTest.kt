package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsAppGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsCategoryConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGroupConfig
import com.joker.defthand.feature.rule.api.model.RuleUsedSubsEntry
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 规则启用决策的回归测试。
 *
 * 覆盖「用户配置 > 类别默认 > 规则组自带 enable」三级决策，以及类别开关作为
 * 批量启用入口的行为：验证订阅把规则组写成 enable=false 后，
 * 打开类别可以一次性启用该类别下的全部规则组。
 *
 * @author Joker.X
 */
class RuleConfigEnableTest {

    private val subsId = 9L
    private val appId = "com.example.app"
    private val categoryKey = 1
    private val categoryName = "开屏广告"

    /** 默认关闭的规则组（订阅作者显式写 enable=false）。 */
    private val disabledGroupKey = 11

    /** 未声明 enable 的规则组（默认启用）。 */
    private val defaultGroupKey = 12

    /**
     * 构造样本订阅。
     *
     * @return 订阅数据
     * @author Joker.X
     */
    private fun buildSubscription(): RawSubscription = RawSubscription(
        id = subsId,
        name = "测试订阅",
        version = 1,
        categories = listOf(
            RawSubscription.RawCategory(key = categoryKey, name = categoryName),
        ),
        apps = listOf(
            RawSubscription.RawApp(
                id = appId,
                name = "示例应用",
                groups = listOf(
                    RawSubscription.RawAppGroup(
                        key = disabledGroupKey,
                        name = "$categoryName-默认关闭",
                        enable = false,
                        rules = listOf(
                            RawSubscription.RawAppRule(
                                key = 1,
                                matches = listOf("[text=\"关闭\"]"),
                            ),
                        ),
                    ),
                    RawSubscription.RawAppGroup(
                        key = defaultGroupKey,
                        name = "$categoryName-默认启用",
                        rules = listOf(
                            RawSubscription.RawAppRule(
                                key = 1,
                                matches = listOf("[text=\"跳过\"]"),
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    /**
     * 构建规则汇总。
     *
     * @param appConfigs 应用配置
     * @param groupConfigs 规则组配置
     * @param categoryConfigs 类别配置
     * @return 规则汇总
     * @author Joker.X
     */
    private fun buildSummary(
        appConfigs: List<RuleSubsAppConfigEntity> = emptyList(),
        groupConfigs: List<RuleSubsGroupConfig> = emptyList(),
        categoryConfigs: List<RuleSubsCategoryConfigEntity> = emptyList(),
    ): RuleSummary = RuleSummaryBuilder.build(
        subscriptions = listOf(
            RuleUsedSubsEntry(
                subsItem = RuleSubsItemEntity(id = subsId, enable = true),
                subscription = buildSubscription(),
            ),
        ),
        appInfoById = mapOf(
            appId to AppInfo(
                id = appId,
                name = "示例应用",
                versionCode = 1,
                versionName = "1.0",
                isSystem = false,
                mtime = 1L,
                hidden = false,
            ),
        ),
        appConfigs = appConfigs,
        groupConfigs = groupConfigs,
        categoryConfigs = categoryConfigs,
    )

    /** 无用户配置时，只有未声明 enable 的规则组生效。 */
    @Test
    fun defaultStateOnlyEnablesGroupsWithoutExplicitFalse() {
        val summary = buildSummary()
        assertEquals(1, summary.appGroupSize)
        val groupKeys = summary.appIdToRules[appId].orEmpty().map { it.group.key }
        assertEquals(listOf(defaultGroupKey), groupKeys)
    }

    /** 打开类别可以一次性启用该类别下显式关闭的规则组。 */
    @Test
    fun enablingCategoryEnablesGroupsMarkedDisabled() {
        val summary = buildSummary(
            categoryConfigs = listOf(
                RuleSubsCategoryConfigEntity(
                    subsId = subsId,
                    categoryKey = categoryKey,
                    enable = true,
                ),
            ),
        )
        assertEquals(2, summary.appGroupSize)
        val groupKeys = summary.appIdToRules[appId].orEmpty().map { it.group.key }.toSet()
        assertEquals(setOf(disabledGroupKey, defaultGroupKey), groupKeys)
    }

    /** 关闭类别会同时关闭该类别下默认启用的规则组。 */
    @Test
    fun disablingCategoryDisablesAllGroupsInIt() {
        val summary = buildSummary(
            categoryConfigs = listOf(
                RuleSubsCategoryConfigEntity(
                    subsId = subsId,
                    categoryKey = categoryKey,
                    enable = false,
                ),
            ),
        )
        assertEquals(0, summary.appGroupSize)
    }

    /** 应用级关闭后，其下全部规则组都不生效。 */
    @Test
    fun disablingAppDisablesAllItsGroups() {
        val summary = buildSummary(
            appConfigs = listOf(
                RuleSubsAppConfigEntity(subsId = subsId, appId = appId, enable = false),
            ),
            categoryConfigs = listOf(
                RuleSubsCategoryConfigEntity(
                    subsId = subsId,
                    categoryKey = categoryKey,
                    enable = true,
                ),
            ),
        )
        assertEquals(0, summary.appGroupSize)
    }

    /** 规则组级开关可以单独打开某个默认关闭的规则组。 */
    @Test
    fun enablingSingleGroupOverridesGroupDefault() {
        val summary = buildSummary(
            groupConfigs = listOf(
                RuleSubsAppGroupConfigEntity(
                    subsId = subsId,
                    appId = appId,
                    groupKey = disabledGroupKey,
                    enable = true,
                ),
            ),
        )
        val groupKeys = summary.appIdToRules[appId].orEmpty().map { it.group.key }.toSet()
        assertEquals(setOf(disabledGroupKey, defaultGroupKey), groupKeys)
    }

    /** 类别开关的展示状态：未配置时按组默认推导，配置后以用户值为准。 */
    @Test
    fun categorySwitchStateFollowsUserConfigThenGroupDefault() {
        val subscription = buildSubscription()
        val category = subscription.categories.first()
        assertTrue(
            RuleGroupPolicy.getCategorySwitchChecked(subscription, category, configEnable = null),
            "类别下存在默认启用的规则组时，未配置的类别开关应为开启",
        )
        assertTrue(
            RuleGroupPolicy.getCategorySwitchChecked(subscription, category, configEnable = true),
            "用户配置优先于组默认",
        )
        assertFalse(
            RuleGroupPolicy.getCategorySwitchChecked(subscription, category, configEnable = false),
        )
    }

    /** 类别下所有规则组都显式关闭时，未配置的类别开关应为关闭。 */
    @Test
    fun categorySwitchIsOffWhenEveryGroupIsExplicitlyDisabled() {
        val subscription = RawSubscription(
            id = subsId,
            name = "全关闭订阅",
            version = 1,
            categories = listOf(
                RawSubscription.RawCategory(key = categoryKey, name = categoryName),
            ),
            apps = listOf(
                RawSubscription.RawApp(
                    id = appId,
                    name = "示例应用",
                    groups = listOf(
                        RawSubscription.RawAppGroup(
                            key = disabledGroupKey,
                            name = "$categoryName-全关闭",
                            enable = false,
                            rules = listOf(
                                RawSubscription.RawAppRule(
                                    key = 1,
                                    matches = listOf("[text=\"关闭\"]"),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertFalse(
            RuleGroupPolicy.getCategorySwitchChecked(
                subscription = subscription,
                category = subscription.categories.first(),
                configEnable = null,
            ),
        )
    }
}
