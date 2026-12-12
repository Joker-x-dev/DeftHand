package com.joker.defthand.feature.rule.impl.navigation

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.joker.defthand.feature.rule.api.navigation.RuleRoutes
import com.joker.defthand.feature.rule.impl.view.RuleA11yEventLogRoute
import com.joker.defthand.feature.rule.impl.view.RuleActivityLogRoute
import com.joker.defthand.feature.rule.impl.view.RuleAppConfigRoute
import com.joker.defthand.feature.rule.impl.view.RuleAppsRoute
import com.joker.defthand.feature.rule.impl.view.RuleBlockA11yAppsRoute
import com.joker.defthand.feature.rule.impl.view.RuleDisableAppsRoute
import com.joker.defthand.feature.rule.impl.editor.view.RuleEditorAppRoute
import com.joker.defthand.feature.rule.impl.editor.view.RuleEditorGroupRoute
import com.joker.defthand.feature.rule.impl.editor.view.RuleEditorRuleRoute
import com.joker.defthand.feature.rule.impl.editor.view.RuleEditorRoute
import com.joker.defthand.feature.rule.impl.view.RuleDisablePagesRoute
import com.joker.defthand.feature.rule.impl.view.RuleGroupDetailRoute
import com.joker.defthand.feature.rule.impl.view.RuleGroupExcludeRoute
import com.joker.defthand.feature.rule.impl.view.RuleGroupsRoute
import com.joker.defthand.feature.rule.impl.view.RuleNodeInspectorRoute
import com.joker.defthand.feature.rule.impl.view.RuleScopeAppsRoute
import com.joker.defthand.feature.rule.impl.view.RuleSettingsRoute
import com.joker.defthand.feature.rule.impl.view.RuleSnapshotDetailRoute
import com.joker.defthand.feature.rule.impl.view.RuleSnapshotRoute
import com.joker.defthand.feature.rule.impl.view.RuleSnapshotSettingsRoute
import com.joker.defthand.feature.rule.impl.view.RuleSubsDetailRoute
import com.joker.defthand.feature.rule.impl.view.RuleSubsRoute
import com.joker.defthand.feature.rule.impl.view.RuleTriggerRoute
import com.joker.defthand.feature.rule.impl.view.RuleWhiteListRoute

/**
 * 规则功能域导航图。
 *
 * @author Joker.X
 */
fun EntryProviderScope<NavKey>.ruleGraph() {
    entry<RuleRoutes.RuleSubs> {
        RuleSubsRoute()
    }
    entry<RuleRoutes.RuleSubsDetail> { navKey ->
        RuleSubsDetailRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleEditor> { navKey ->
        RuleEditorRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleEditorApp> { key ->

        RuleEditorAppRoute(navKey = key)

    }

    entry<RuleRoutes.RuleEditorGroup> { navKey ->
        RuleEditorGroupRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleEditorRule> { navKey ->
        RuleEditorRuleRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleApps> {
        RuleAppsRoute()
    }
    entry<RuleRoutes.RuleAppConfig> { navKey ->
        RuleAppConfigRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleGroups> { navKey ->
        RuleGroupsRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleGroupDetail> { navKey ->
        RuleGroupDetailRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleGroupExclude> { navKey ->
        RuleGroupExcludeRoute(navKey = navKey)
    }
    entry<RuleRoutes.RuleTriggers> {
        RuleTriggerRoute()
    }
    entry<RuleRoutes.RuleWhiteList> {
        RuleWhiteListRoute()
    }
    entry<RuleRoutes.RuleSettings> {
        RuleSettingsRoute()
    }
    entry<RuleRoutes.RuleScopeApps> {
        RuleScopeAppsRoute()
    }
    entry<RuleRoutes.RuleBlockA11yApps> {
        RuleBlockA11yAppsRoute()
    }
    entry<RuleRoutes.RuleA11yEventLogs> {
        RuleA11yEventLogRoute()
    }
    entry<RuleRoutes.RuleActivityLogs> {
        RuleActivityLogRoute()
    }
    entry<RuleRoutes.RuleDisableApps> {
        RuleDisableAppsRoute()
    }
    entry<RuleRoutes.RuleDisablePages> {
        RuleDisablePagesRoute()
    }
    entry<RuleRoutes.RuleSnapshot> {
        RuleSnapshotRoute()
    }
    entry<RuleRoutes.RuleSnapshotSettings> {
        RuleSnapshotSettingsRoute()
    }
    entry<RuleRoutes.RuleSnapshotDetail> { navKey ->
        RuleSnapshotDetailRoute(navKey = navKey)
    }
    entry<RuleRoutes.NodeInspector> {
        RuleNodeInspectorRoute()
    }
}
