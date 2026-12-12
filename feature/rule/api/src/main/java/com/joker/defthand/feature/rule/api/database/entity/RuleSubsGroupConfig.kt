package com.joker.defthand.feature.rule.api.database.entity

/**
 * 规则组用户配置。
 *
 * 应用规则组与全局规则组共用启用状态与排除配置，实现类位于数据库实体包。
 * 每张表的主键都包含订阅 ID，切换订阅不会互相污染配置。
 *
 * @author Joker.X
 */
interface RuleSubsGroupConfig {
    /** 订阅 ID */
    val subsId: Long

    /** 规则组键 */
    val groupKey: Int

    /** 用户设置的启用状态，null 表示跟随规则组默认值 */
    val enable: Boolean?

    /** 排除的应用与页面配置文本 */
    val exclude: String
}
