package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 规则触发记录表
 *
 * 每次规则命中并执行动作后写入一条，用于「触发记录」页面与首页「最近命中」。
 * 记录只保存定位信息（订阅、规则组、规则下标），规则名称在展示时从订阅正文解析，
 * 避免订阅更新后记录里留下过期文案。
 *
 * @param id 自增主键
 * @param ctime 触发时间
 * @param appId 触发时的应用包名
 * @param activityId 触发时的界面名
 * @param subsId 所属订阅 ID
 * @param subsVersion 触发时的订阅版本
 * @param groupKey 所属规则组键
 * @param groupType 规则组类型，取值见 `RuleGroupType`
 * @param ruleIndex 规则在规则组内的下标
 * @param ruleKey 规则键
 * @param success 动作是否执行成功
 * @param costMs 动作执行耗时，毫秒
 * @author Joker.X
 */
@Entity(tableName = "rule_action_log")
data class RuleActionLogEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Int = 0,
    @ColumnInfo(name = "ctime") val ctime: Long,
    @ColumnInfo(name = "app_id") val appId: String,
    @ColumnInfo(name = "activity_id") val activityId: String? = null,
    @ColumnInfo(name = "subs_id") val subsId: Long,
    @ColumnInfo(name = "subs_version") val subsVersion: Int,
    @ColumnInfo(name = "group_key") val groupKey: Int,
    @ColumnInfo(name = "group_type") val groupType: Int,
    @ColumnInfo(name = "rule_index") val ruleIndex: Int,
    @ColumnInfo(name = "rule_key") val ruleKey: Int? = null,
    // 列默认值与 3 → 4 迁移保持一致，保证新建库与升级库的表结构相同
    @ColumnInfo(name = "success", defaultValue = "1") val success: Boolean = true,
    @ColumnInfo(name = "cost_ms", defaultValue = "0") val costMs: Long = 0,
)
