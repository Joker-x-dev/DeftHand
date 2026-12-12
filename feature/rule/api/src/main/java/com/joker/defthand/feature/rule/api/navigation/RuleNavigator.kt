package com.joker.defthand.feature.rule.api.navigation

import androidx.navigation3.runtime.NavKey
import com.joker.defthand.core.navigation.navigate

/**
 * 规则功能域导航入口。
 *
 * @author Joker.X
 */
object RuleNavigator {
    /** 打开应用白名单页面。 */
    fun toRuleWhiteList() = navigate(RuleRoutes.RuleWhiteList)

    /** 打开订阅列表页面。 */
    fun toRuleSubs() = navigate(RuleRoutes.RuleSubs)

    /**
     * 打开订阅详情页面。
     *
     * @param subscriptionId 订阅 ID，为空表示新建订阅
     * @author Joker.X
     */
    fun toRuleSubsDetail(subscriptionId: Long? = null) =
        navigate(RuleRoutes.RuleSubsDetail(subscriptionId = subscriptionId))

    /**
     * 打开规则编辑模式主页。
     *
     * 编辑模式与详情模式完全分离，详情页只查看与启用，编辑页负责改写订阅正文。
     *
     * @param subscriptionId 订阅 ID，为空表示新建订阅
     * @author Joker.X
     */
    fun toRuleEditor(subscriptionId: Long? = null) =
        navigate(RuleRoutes.RuleEditor(subscriptionId = subscriptionId))

    /**
     * 打开应用编辑页面。
     *
     * @param subscriptionId 订阅 ID
     * @param appId 应用包名
     * @author Joker.X
     */
    fun toRuleEditorApp(subscriptionId: Long?, appId: String) =
        navigate(RuleRoutes.RuleEditorApp(subscriptionId = subscriptionId, appId = appId))

    /**
     * 打开规则组编辑页面。
     *
     * @param subscriptionId 订阅 ID
     * @param scope 规则组作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 规则组键，为空表示新建
     * @author Joker.X
     */
    fun toRuleEditorGroup(
        subscriptionId: Long,
        scope: RuleRoutes.RuleGroupScope,
        appId: String? = null,
        groupKey: Int? = null,
    ) = navigate(
        RuleRoutes.RuleEditorGroup(
            subscriptionId = subscriptionId,
            scope = scope,
            appId = appId,
            groupKey = groupKey,
        ),
    )

    /**
     * 打开规则编辑页面。
     *
     * @param subscriptionId 订阅 ID
     * @param scope 规则组作用域
     * @param appId 所属应用包名，全局规则组为空
     * @param groupKey 所属规则组键
     * @param ruleIndex 规则在组内的下标，为空表示新建
     * @author Joker.X
     */
    fun toRuleEditorRule(
        subscriptionId: Long,
        scope: RuleRoutes.RuleGroupScope,
        appId: String? = null,
        groupKey: Int,
        ruleIndex: Int? = null,
    ) = navigate(
        RuleRoutes.RuleEditorRule(
            subscriptionId = subscriptionId,
            scope = scope,
            appId = appId,
            groupKey = groupKey,
            ruleIndex = ruleIndex,
        ),
    )

    /** 打开无障碍事件日志页面。 */
    fun toRuleA11yEventLogs() = navigate(RuleRoutes.RuleA11yEventLogs)

    /** 打开界面日志页面。 */
    fun toRuleActivityLogs() = navigate(RuleRoutes.RuleActivityLogs)

    /** 打开局部无障碍白名单页面。 */
    fun toRuleScopeApps() = navigate(RuleRoutes.RuleScopeApps)

    /** 打开屏蔽无障碍列表页面。 */
    fun toRuleBlockA11yApps() = navigate(RuleRoutes.RuleBlockA11yApps)

    /** 打开应用列表页面。 */
    fun toRuleApps() = navigate(RuleRoutes.RuleApps)

    /**
     * 打开应用规则组配置页面。
     *
     * @param appId 应用包名
     * @param focusSubsId 需要聚焦定位的订阅 ID，为空表示不定位
     * @param focusGroupKey 需要聚焦定位的规则组键
     * @param focusGlobal 聚焦的规则组是否为全局规则组
     * @author Joker.X
     */
    fun toRuleAppConfig(
        appId: String,
        focusSubsId: Long? = null,
        focusGroupKey: Int? = null,
        focusGlobal: Boolean = false,
    ) = navigate(
        RuleRoutes.RuleAppConfig(
            appId = appId,
            focusSubsId = focusSubsId,
            focusGroupKey = focusGroupKey,
            focusGlobal = focusGlobal,
        ),
    )

    /**
     * 打开规则组列表页面。
     *
     * @param subscriptionId 订阅 ID
     * @param categoryKey 规则类别键，与 appId 互斥
     * @param appId 应用包名，与 categoryKey 互斥
     * @author Joker.X
     */
    fun toRuleGroups(
        subscriptionId: Long,
        categoryKey: Int? = null,
        appId: String? = null,
    ) = navigate(
        RuleRoutes.RuleGroups(
            subscriptionId = subscriptionId,
            categoryKey = categoryKey,
            appId = appId,
        ),
    )

    /**
     * 打开规则组详情页面。
     *
     * @param subscriptionId 订阅 ID
     * @param groupKey 规则组键
     * @param appId 所属应用包名，全局规则组为空
     * @param global 是否为全局规则组
     * @author Joker.X
     */
    fun toRuleGroupDetail(
        subscriptionId: Long,
        groupKey: Int,
        appId: String? = null,
        global: Boolean? = null,
    ) = navigate(
        RuleRoutes.RuleGroupDetail(
            subscriptionId = subscriptionId,
            groupKey = groupKey,
            appId = appId,
            global = global,
        ),
    )

    /**
     * 打开规则组排除配置页面。
     *
     * @param subscriptionId 订阅 ID
     * @param groupKey 规则组键
     * @author Joker.X
     */
    fun toRuleGroupExclude(
        subscriptionId: Long,
        groupKey: Int,
        appId: String? = null,
    ) = navigate(
        RuleRoutes.RuleGroupExclude(
            subscriptionId = subscriptionId,
            groupKey = groupKey,
            appId = appId,
        ),
    )

    /** 打开触发记录页面。 */
    fun toRuleTriggers() = navigate(RuleRoutes.RuleTriggers)

    /** 打开规则设置页面。 */
    fun toRuleSettings() = navigate(RuleRoutes.RuleSettings)

    /** 打开按应用禁用页面。 */
    fun toRuleDisableApps() = navigate(RuleRoutes.RuleDisableApps)

    /** 打开按页面禁用页面。 */
    fun toRuleDisablePages() = navigate(RuleRoutes.RuleDisablePages)

    /** 打开快照审查页面。 */
    fun toRuleSnapshot() = navigate(RuleRoutes.RuleSnapshot)

    /** 打开快照设置页面。 */
    fun toRuleSnapshotSettings() = navigate(RuleRoutes.RuleSnapshotSettings)

    /**
     * 打开快照详情页面。
     *
     * @param snapshotId 快照主键
     * @author Joker.X
     */
    fun toRuleSnapshotDetail(snapshotId: Long) =
        navigate(RuleRoutes.RuleSnapshotDetail(snapshotId = snapshotId))

    /** 打开节点检查页面。 */
    fun toNodeInspector() = navigate(RuleRoutes.NodeInspector)

    /**
     * 通用跳转入口，供调用方按业务语义传参。
     *
     * @param route 目标路由
     */
    fun to(route: NavKey) = navigate(route)
}
