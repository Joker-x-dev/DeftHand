package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.RuleScopePolicy

/**
 * 应用规则。
 *
 * 作用范围由应用包名、界面名与版本匹配器共同决定；版本匹配器不命中时整条规则失效。
 * 版本匹配器规则级优先，规则级未声明时回退到规则组级。
 *
 * @param rule 规则定义
 * @param g 所属应用规则组
 * @param appInfo 当前安装的应用信息，未安装时为 null
 * @author Joker.X
 */
class AppRule(
    rule: RawSubscription.RawAppRule,
    g: ResolvedAppGroup,
    appInfo: AppInfo?,
) : ResolvedRule(rule, g) {

    /** 所属规则组。 */
    val group = g.group

    /** 所属应用。 */
    val app = g.app

    /** 版本匹配器是否命中。 */
    val enable = RuleScopePolicy.appVersionMatches(group, rule, appInfo)

    /** 应用包名。 */
    val appId = app.id

    private val activityIds = RuleScopePolicy.fixActivities(app.id, rule.activityIds ?: group.activityIds)

    private val excludeActivityIds =
        (RuleScopePolicy.fixActivities(app.id, rule.excludeActivityIds ?: group.excludeActivityIds) +
            excludeData.activityIds.filter { it.first == appId }.map { it.second }).distinct()

    override val type = "app"

    override fun matchActivity(appId: String, activityId: String?): Boolean {
        if (!enable) return false
        if (appId != app.id) return false
        activityId ?: return true
        if (excludeActivityIds.any { activityId.startsWith(it) }) return false
        return activityIds.isEmpty() || activityIds.any { activityId.startsWith(it) }
    }
}
