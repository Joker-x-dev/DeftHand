package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.database.entity.RuleSubsCategoryConfigEntity
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.ExcludeData
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGroupConfig

/**
 * 规则组启用状态决策。
 *
 * 用户配置优先于订阅默认值；对全局规则组还需叠加按应用的内置禁用、用户排除与
 * 桌面/系统应用开关，最终决定该规则组在某个应用内是否生效。
 *
 * @author Joker.X
 */
object RuleGroupPolicy {

    /**
     * 读取类别启用状态。
     *
     * 已保存的 null 表示使用各规则组默认值，而不是类别默认值。
     *
     * @param category 类别定义
     * @param categoryConfig 类别用户配置，null 表示未配置
     * @return 类别启用状态，未知时返回 null
     * @author Joker.X
     */
    fun getCategoryEnabled(
        category: RawSubscription.RawCategory?,
        categoryConfig: RuleSubsCategoryConfigEntity?,
    ): Boolean? = if (categoryConfig != null) {
        categoryConfig.enable
    } else {
        category?.enable
    }

    /**
     * 计算类别开关的展示状态。
     *
     * 用户配置优先；其次取类别自带默认值；都未设置时按该类别下是否存在默认启用的规则组推导，
     * 使「订阅把组全部写成 enable=false」的订阅在打开类别后能一次性启用该类别。
     *
     * @param subscription 所属订阅
     * @param category 类别定义
     * @param configEnable 类别用户配置值，null 表示未配置
     * @return 类别开关是否打开
     * @author Joker.X
     */
    fun getCategorySwitchChecked(
        subscription: RawSubscription,
        category: RawSubscription.RawCategory,
        configEnable: Boolean?,
    ): Boolean {
        if (configEnable != null) return configEnable
        category.enable?.let { return it }
        return subscription.getCategoryApps(category.key)
            .any { app -> app.groups.any { it.enable != false } }
    }

    /**
     * 计算应用开关的展示状态。
     *
     * 应用未显式配置时默认打开：应用已安装即代表用户可能希望其规则生效。
     *
     * @param configEnable 应用用户配置值，null 表示未配置
     * @return 应用开关是否打开
     * @author Joker.X
     */
    fun getAppSwitchChecked(configEnable: Boolean?): Boolean = configEnable ?: true

    /**
     * 计算全局规则组开关的展示状态。
     *
     * @param group 全局规则组定义
     * @param configEnable 全局规则组用户配置值，null 表示未配置
     * @return 全局规则组开关是否打开
     * @author Joker.X
     */
    fun getGlobalGroupSwitchChecked(
        group: RawSubscription.RawGlobalGroup,
        configEnable: Boolean?,
    ): Boolean = configEnable ?: group.enable ?: true

    /**
     * 读取规则组启用状态。
     *
     * @param group 规则组定义
     * @param configEnable 规则组用户配置值，null 表示未配置
     * @param category 所属类别
     * @param categoryConfigEnable 类别用户配置值，null 表示未配置
     * @return 规则组是否启用
     * @author Joker.X
     */
    fun getGroupEnabled(
        group: RawSubscription.RawGroupProps,
        configEnable: Boolean?,
        category: RawSubscription.RawCategory? = null,
        categoryConfigEnable: Boolean? = null,
    ): Boolean = group.valid && when (group) {
        is RawSubscription.RawAppGroup -> configEnable
            ?: categoryConfigEnable
            ?: category?.enable
            ?: group.enable
            ?: true

        is RawSubscription.RawGlobalGroup -> configEnable ?: group.enable ?: true
    }

    /**
     * 计算全局规则组在指定应用内是否勾选。
     *
     * @param subscription 所属订阅
     * @param excludeData 规则组排除配置
     * @param group 全局规则组
     * @param appId 应用包名
     * @param launcherAppId 桌面应用包名
     * @param systemAppIds 系统应用包名集合
     * @return 勾选状态，内置禁用时返回 null
     * @author Joker.X
     */
    fun getGlobalGroupChecked(
        subscription: RawSubscription,
        excludeData: ExcludeData,
        group: RawSubscription.RawGlobalGroup,
        appId: String,
        launcherAppId: String,
        systemAppIds: Set<String>,
    ): Boolean? {
        if (subscription.getGlobalGroupInnerDisabled(group, appId)) {
            return null
        }
        excludeData.appIds[appId]?.let { return !it }
        if (group.appIdEnable[appId] == true) return true
        if (appId == launcherAppId) {
            return group.matchLauncher ?: false
        }
        if (appId in systemAppIds) {
            return group.matchSystemApp ?: false
        }
        return group.matchAnyApp ?: true
    }

    /**
     * 计算规则组在指定应用内的实际启用状态。
     *
     * @param subscription 所属订阅
     * @param group 规则组定义
     * @param appId 应用包名，全局规则组必填
     * @param subsConfig 规则组用户配置
     * @param categoryConfig 类别用户配置，null 表示未配置
     * @param launcherAppId 桌面应用包名
     * @param systemAppIds 系统应用包名集合
     * @return 实际是否启用
     * @author Joker.X
     */
    fun getActualGroupChecked(
        subscription: RawSubscription,
        group: RawSubscription.RawGroupProps,
        appId: String?,
        subsConfig: RuleSubsGroupConfig?,
        categoryConfig: RuleSubsCategoryConfigEntity?,
        launcherAppId: String,
        systemAppIds: Set<String>,
    ): Boolean {
        if (!group.valid) return false
        return if (appId != null && group is RawSubscription.RawGlobalGroup) {
            getGlobalGroupChecked(
                subscription = subscription,
                excludeData = ExcludeData.parse(subsConfig?.exclude),
                group = group,
                appId = appId,
                launcherAppId = launcherAppId,
                systemAppIds = systemAppIds,
            )
        } else {
            getGroupEnabled(
                group = group,
                configEnable = subsConfig?.enable,
                category = subscription.getCategory(group.name),
                categoryConfigEnable = categoryConfig?.enable,
            )
        } ?: false
    }

    /**
     * 规则组不可开启的原因。
     *
     * 与 gkd 的规则限制一致：订阅未启用、应用总开关关闭、全局规则组总开关关闭属于「暂时不可用」，
     * 订阅内针对该应用内置禁用则属于「强制开启也无效」。
     *
     * @author Joker.X
     */
    enum class RuleRestriction {
        /** 订阅内对该应用内置禁用，强制开启无效 */
        InnerDisabled,

        /** 规则组自身不合法 */
        Invalid,

        /** 所属订阅未启用 */
        SubscriptionDisabled,

        /** 应用总开关已关闭 */
        AppDisabled,

        /** 全局规则组总开关已关闭 */
        GlobalGroupDisabled,
    }

    /**
     * 规则组开关的展示与可操作状态。
     *
     * @param configuredEnabled 开关显示状态，用户配置优先、否则取规则组默认值
     * @param canEnable 是否允许用户开启开关
     * @param restriction 不可开启或暂时不可用的原因，为空表示正常
     * @param hasCustomSetting 是否存在用户自定义配置
     * @author Joker.X
     */
    data class RuleControlState(
        val configuredEnabled: Boolean,
        val canEnable: Boolean = true,
        val restriction: RuleRestriction? = null,
        val hasCustomSetting: Boolean = false,
    ) {
        /** 是否显示为「不可用」标记。 */
        val blocked: Boolean
            get() = !canEnable
    }

    /**
     * 计算规则组在指定应用内的开关展示与可操作状态。
     *
     * 全局规则组在应用页内的开关是**按应用**的覆盖值（写入排除配置），
     * 与应用规则组写规则组总开关的行为不同，判定与写入必须成对使用。
     *
     * @param subscription 所属订阅
     * @param group 规则组定义
     * @param appId 当前应用包名，全局规则组必填
     * @param configEnable 规则组用户配置值，null 表示未配置
     * @param category 所属类别
     * @param categoryConfigEnable 类别用户配置值，null 表示未配置
     * @param subscriptionEnabled 所属订阅是否启用
     * @param appEnabled 该应用总开关是否启用
     * @param launcherAppId 桌面应用包名
     * @param systemAppIds 系统应用包名集合
     * @param excludeData 该规则组的排除配置
     * @return 开关状态
     * @author Joker.X
     */
    fun controlState(
        subscription: RawSubscription,
        group: RawSubscription.RawGroupProps,
        appId: String?,
        configEnable: Boolean?,
        category: RawSubscription.RawCategory? = null,
        categoryConfigEnable: Boolean? = null,
        subscriptionEnabled: Boolean = true,
        appEnabled: Boolean = true,
        launcherAppId: String = "",
        systemAppIds: Set<String> = emptySet(),
        excludeData: ExcludeData = ExcludeData(emptyMap(), emptySet()),
    ): RuleControlState {
        val inApp = group is RawSubscription.RawGlobalGroup && appId != null
        return if (inApp) {
            val globalAppId = checkNotNull(appId)
            // 忽略用户排除后的默认适用性；null 表示订阅内对该应用内置禁用
            val globalDefault = getGlobalGroupChecked(
                subscription = subscription,
                excludeData = ExcludeData(emptyMap(), emptySet()),
                group = group as RawSubscription.RawGlobalGroup,
                appId = globalAppId,
                launcherAppId = launcherAppId,
                systemAppIds = systemAppIds,
            )
            val override = excludeData.appIds[globalAppId]?.not()
            val restriction = when {
                !group.valid -> RuleRestriction.Invalid
                globalDefault == null -> RuleRestriction.InnerDisabled
                !subscriptionEnabled -> RuleRestriction.SubscriptionDisabled
                else -> null
            }
            RuleControlState(
                configuredEnabled = override ?: (globalDefault == true),
                canEnable = group.valid && globalDefault != null,
                restriction = restriction,
                hasCustomSetting = override != null,
            )
        } else {
            RuleControlState(
                configuredEnabled = getGroupEnabled(
                    group = group,
                    configEnable = configEnable,
                    category = category,
                    categoryConfigEnable = categoryConfigEnable,
                ),
                canEnable = group.valid,
                restriction = buildList {
                    if (!group.valid) add(RuleRestriction.Invalid)
                    if (!subscriptionEnabled) add(RuleRestriction.SubscriptionDisabled)
                    if (group is RawSubscription.RawAppGroup && !appEnabled) add(RuleRestriction.AppDisabled)
                }.firstOrNull(),
                hasCustomSetting = configEnable != null,
            )
        }
    }
}
