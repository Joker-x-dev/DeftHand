package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGlobalGroupConfigEntity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGroupConfig
import com.joker.defthand.feature.rule.api.model.ExcludeData

/**
 * 已解析的规则组。
 *
 * 组合订阅正文中的规则组定义、所属订阅索引与用户配置，是规则匹配的最小归属单元。
 * 用户配置为 null 表示沿用规则组默认值。
 *
 * @param group 规则组定义
 * @param subscription 所属订阅
 * @param subsItem 所属订阅索引
 * @param config 用户配置
 * @author Joker.X
 */
sealed class ResolvedGroup(
    open val group: RawSubscription.RawGroupProps,
    val subscription: RawSubscription,
    val subsItem: RuleSubsItemEntity,
    val config: RuleSubsGroupConfig?,
) {
    /** 规则组的排除配置。 */
    val excludeData by lazy { ExcludeData.parse(config?.exclude) }

    /** 规则组归属的应用包名，全局规则组为 null。 */
    abstract val appId: String?
}

/**
 * 应用规则组。
 *
 * @param group 规则组定义
 * @param subscription 所属订阅
 * @param subsItem 所属订阅索引
 * @param config 用户配置
 * @param app 所属应用
 * @param enable 该规则组当前是否启用
 * @author Joker.X
 */
class ResolvedAppGroup(
    override val group: RawSubscription.RawAppGroup,
    subscription: RawSubscription,
    subsItem: RuleSubsItemEntity,
    config: RuleSubsGroupConfig?,
    val app: RawSubscription.RawApp,
    val enable: Boolean,
) : ResolvedGroup(group, subscription, subsItem, config) {
    override val appId: String?
        get() = app.id
}

/**
 * 全局规则组。
 *
 * @param group 规则组定义
 * @param subscription 所属订阅
 * @param subsItem 所属订阅索引
 * @param config 用户配置
 * @author Joker.X
 */
class ResolvedGlobalGroup(
    override val group: RawSubscription.RawGlobalGroup,
    subscription: RawSubscription,
    subsItem: RuleSubsItemEntity,
    config: RuleSubsGlobalGroupConfigEntity?,
) : ResolvedGroup(group, subscription, subsItem, config) {
    override val appId: String?
        get() = null

    /** 因存在同名应用规则组而禁用本全局规则组的应用集合。 */
    val groupExcludeAppIds by lazy {
        subscription.globalGroupAppGroupNameDisableMap[group.key] ?: emptySet()
    }
}
