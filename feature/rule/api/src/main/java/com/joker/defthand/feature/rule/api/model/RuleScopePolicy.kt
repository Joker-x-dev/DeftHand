package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.core.model.entity.AppInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.ExcludeData

/**
 * 全局规则内单个应用的作用范围。
 *
 * @param enabled 该应用下是否启用本规则
 * @param included 生效界面
 * @param excluded 排除界面
 * @author Joker.X
 */
data class GlobalAppScope(
    val enabled: Boolean,
    val included: List<String>,
    val excluded: List<String>,
)

/**
 * 规则作用范围判定。
 *
 * 执行期与设置页共用同一套纯函数，保证「界面显示的勾选状态」与「实际是否生效」不会分叉。
 *
 * @author Joker.X
 */
object RuleScopePolicy {

    /**
     * 补全相对界面名。
     *
     * `.FooActivity` 会补成 `应用包名.FooActivity`；已经是全限定类名的原样返回。
     * 注意规则里的 `activityIds` 必须写全限定类名，清单里的 `包名/.FooActivity` 形式不会被补全，
     * 会导致匹配永远失败。
     *
     * @param appId 应用包名
     * @param values 界面名列表
     * @return 补全后的界面名列表
     * @author Joker.X
     */
    fun fixActivities(appId: String, values: List<String>?): List<String> =
        values.orEmpty().map { if (it.startsWith('.')) appId + it else it }

    /**
     * 判断版本匹配器是否命中。
     *
     * @param props 带版本匹配器的定义
     * @param info 当前安装的应用信息，未安装时为 null
     * @return 命中或无法判断时返回 true
     * @author Joker.X
     */
    fun versionMatches(props: RawSubscription.RawAppRuleProps, info: AppInfo?): Boolean =
        info == null || (
            props.versionCode?.match(info.versionCode) != false &&
                props.versionName?.match(info.versionName) != false
            )

    /**
     * 判断全局规则中的应用例外是否启用。
     *
     * @param app 应用例外定义
     * @param info 当前安装的应用信息
     * @return 启用时返回 true
     * @author Joker.X
     */
    fun globalAppEnabled(app: RawSubscription.RawGlobalApp, info: AppInfo?): Boolean =
        app.enable ?: versionMatches(app, info)

    /**
     * 构造全局规则中的应用作用范围。
     *
     * @param app 应用例外定义
     * @param info 当前安装的应用信息
     * @return 应用作用范围
     * @author Joker.X
     */
    fun globalScope(app: RawSubscription.RawGlobalApp, info: AppInfo?): GlobalAppScope = GlobalAppScope(
        enabled = globalAppEnabled(app, info),
        included = fixActivities(app.id, app.activityIds),
        excluded = fixActivities(app.id, app.excludeActivityIds),
    )

    /**
     * 判断应用规则组与规则的版本匹配器是否命中。
     *
     * 规则级优先，规则级未声明时回退到规则组级。
     *
     * @param group 规则组定义
     * @param rule 规则定义
     * @param info 当前安装的应用信息
     * @return 命中或无法判断时返回 true
     * @author Joker.X
     */
    fun appVersionMatches(
        group: RawSubscription.RawAppGroup,
        rule: RawSubscription.RawAppRule,
        info: AppInfo?,
    ): Boolean = info == null || (
        (rule.versionCode ?: group.versionCode)?.match(info.versionCode) != false &&
            (rule.versionName ?: group.versionName)?.match(info.versionName) != false
        )

    /**
     * 查找全局规则中声明该应用的例外配置。
     *
     * @param group 全局规则组
     * @param rule 全局规则
     * @param appId 应用包名
     * @return 应用例外定义，未声明时返回 null
     * @author Joker.X
     */
    fun globalApp(
        group: RawSubscription.RawGlobalGroup,
        rule: RawSubscription.RawGlobalRule?,
        appId: String,
    ): RawSubscription.RawGlobalApp? =
        (rule?.apps ?: group.apps).orEmpty().lastOrNull { it.id == appId }

    /**
     * 计算全局规则在未声明应用例外时的默认作用范围。
     *
     * @param group 全局规则组
     * @param rule 全局规则
     * @param appId 应用包名
     * @param launcherAppId 桌面应用包名
     * @param systemAppIds 系统应用包名集合
     * @return 默认是否生效
     * @author Joker.X
     */
    fun globalDefault(
        group: RawSubscription.RawGlobalGroup,
        rule: RawSubscription.RawGlobalRule?,
        appId: String,
        launcherAppId: String,
        systemAppIds: Set<String>,
    ): Boolean {
        if (globalApp(group, rule, appId) != null) return true
        if (appId == launcherAppId && !(rule?.matchLauncher ?: group.matchLauncher ?: false)) {
            return false
        }
        if (appId in systemAppIds && !(rule?.matchSystemApp ?: group.matchSystemApp ?: false)) {
            return false
        }
        return rule?.matchAnyApp ?: group.matchAnyApp ?: true
    }

    /**
     * 判断全局规则是否允许作用于指定应用。
     *
     * @param group 全局规则组
     * @param rule 全局规则
     * @param appId 应用包名
     * @param info 当前安装的应用信息
     * @param groupExcluded 是否被规则组的同名应用规则组禁用
     * @return 允许时返回 true
     * @author Joker.X
     */
    fun globalRuleAllowed(
        group: RawSubscription.RawGlobalGroup,
        rule: RawSubscription.RawGlobalRule?,
        appId: String,
        info: AppInfo?,
        groupExcluded: Boolean,
    ): Boolean = !groupExcluded &&
        globalApp(group, rule, appId)?.let { globalAppEnabled(it, info) } != false

    /**
     * 判定全局规则是否作用于当前界面。
     *
     * 判定顺序：规则组排除 → 应用例外是否启用 → 用户排除 → 用户排除界面 →
     * 规则自带排除界面 → 用户强制包含 → 应用例外生效界面 → 默认作用范围。
     *
     * @param app 应用作用范围，未声明例外时为 null
     * @param defaultEnabled 未声明例外时的默认是否生效
     * @param appId 应用包名
     * @param activityId 当前界面名
     * @param groupExcluded 是否被规则组的同名应用规则组禁用
     * @param exclude 用户排除配置
     * @return 生效时返回 true
     * @author Joker.X
     */
    fun matchGlobalActivity(
        app: GlobalAppScope?,
        defaultEnabled: Boolean,
        appId: String,
        activityId: String?,
        groupExcluded: Boolean,
        exclude: ExcludeData,
    ): Boolean {
        if (groupExcluded || app?.enabled == false) return false
        if (exclude.appIds[appId] == true) return false
        // 用户按页面排除时使用精确界面名
        if (activityId != null && appId to activityId in exclude.activityIds) return false
        if (activityId != null && app?.excluded.orEmpty().any(activityId::startsWith)) return false
        if (exclude.appIds[appId] == false) return true
        if (app != null) {
            return activityId == null ||
                app.included.isEmpty() ||
                app.included.any(activityId::startsWith)
        }
        return defaultEnabled
    }
}
