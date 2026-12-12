package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import com.joker.defthand.feature.rule.api.database.entity.RuleSubsGroupConfig

/**
 * 全局规则组的用户配置。
 *
 * @param subsId 订阅 ID
 * @param groupKey 规则组键
 * @param enable 用户设置的启用状态，null 表示跟随规则组默认值
 * @param exclude 排除的应用与页面配置文本
 * @author Joker.X
 */
@Entity(
    tableName = "rule_subs_global_group_config",
    primaryKeys = ["subs_id", "group_key"],
)
data class RuleSubsGlobalGroupConfigEntity(
    @ColumnInfo(name = "subs_id") override val subsId: Long,
    @ColumnInfo(name = "group_key") override val groupKey: Int,
    @ColumnInfo(name = "enable") override val enable: Boolean? = null,
    @ColumnInfo(name = "exclude", defaultValue = "") override val exclude: String = "",
) : RuleSubsGroupConfig
