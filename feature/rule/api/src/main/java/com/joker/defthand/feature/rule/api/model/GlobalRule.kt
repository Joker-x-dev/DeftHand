package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.core.data.repository.AppInfoRepository
import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.GlobalAppScope
import com.joker.defthand.feature.rule.api.model.RuleScopePolicy
import com.joker.defthand.feature.rule.api.model.launcherAppId

/**
 * 全局规则。
 *
 * 默认对所有应用生效，通过规则自带的 `apps` 应用例外、用户排除配置与桌面/系统应用开关收窄范围。
 * 具体判定全部委托给 [RuleScopePolicy]，与设置页共用同一套规则，避免显示状态与实际生效分叉。
 *
 * @param rawRule 规则定义
 * @param g 所属全局规则组
 * @param appInfoCache 当前安装的应用信息，键为包名
 * @author Joker.X
 */
class GlobalRule(
    private val rawRule: RawSubscription.RawGlobalRule,
    g: ResolvedGlobalGroup,
    private val appInfoCache: Map<String, AppInfo>,
) : ResolvedRule(rule = rawRule, g = g) {

    /** 因同名应用规则组而禁用本规则组的应用集合。 */
    val groupExcludeAppIds = g.groupExcludeAppIds

    /** 全局规则组定义。 */
    val group = g.group

    private val matchAnyApp = rawRule.matchAnyApp ?: group.matchAnyApp ?: true
    private val matchLauncher = rawRule.matchLauncher ?: group.matchLauncher ?: false
    private val matchSystemApp = rawRule.matchSystemApp ?: group.matchSystemApp ?: false

    /** 规则级应用例外，未安装的应用不参与匹配。 */
    private val apps: Map<String, GlobalAppScope> =
        (rawRule.apps ?: group.apps).orEmpty()
            .filter { appInfoCache.isEmpty() || it.id in appInfoCache }
            .associate { it.id to RuleScopePolicy.globalScope(it, appInfoCache[it.id]) }

    override val type = "global"

    override fun matchActivity(appId: String, activityId: String?): Boolean =
        RuleScopePolicy.matchGlobalActivity(
            app = apps[appId],
            defaultEnabled = matchAnyApp &&
                (matchLauncher || appId != launcherAppId) &&
                (matchSystemApp || appId !in AppInfoRepository.systemAppsFlow.value),
            appId = appId,
            activityId = activityId,
            groupExcluded = appId in groupExcludeAppIds,
            exclude = excludeData,
        )
}
