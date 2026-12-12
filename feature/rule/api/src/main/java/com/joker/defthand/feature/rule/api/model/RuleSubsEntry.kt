package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.database.entity.RuleSubsItemEntity
import com.joker.defthand.feature.rule.api.model.RawSubscription

/**
 * 订阅索引与订阅正文的组合项。
 *
 * 订阅索引保存在数据库、正文保存在文件中，读取订阅列表时需要按索引顺序组合两者，
 * 正文读取失败时以 null 表示，交由页面决定展示方式。
 *
 * @author Joker.X
 */
sealed class RuleSubsEntry {
    /** 订阅索引 */
    abstract val subsItem: RuleSubsItemEntity

    /** 订阅正文，读取失败时为 null */
    abstract val subscription: RawSubscription?
}

/**
 * 订阅列表项，正文可能缺失。
 *
 * @param subsItem 订阅索引
 * @param subscription 订阅正文
 * @author Joker.X
 */
data class RuleSubsViewEntry(
    override val subsItem: RuleSubsItemEntity,
    override val subscription: RawSubscription?,
) : RuleSubsEntry()

/**
 * 参与规则匹配的订阅项，正文必然存在且启用。
 *
 * @param subsItem 订阅索引
 * @param subscription 订阅正文
 * @author Joker.X
 */
data class RuleUsedSubsEntry(
    override val subsItem: RuleSubsItemEntity,
    override val subscription: RawSubscription,
) : RuleSubsEntry()
