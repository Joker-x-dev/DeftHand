package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * 订阅内规则类别的启用配置。
 *
 * 类别默认值来自订阅文件，用户覆盖后以本表为准。
 *
 * @param subsId 订阅 ID
 * @param categoryKey 类别键
 * @param enable 用户设置的启用状态，null 表示跟随类别默认值
 * @author Joker.X
 */
@Entity(
    tableName = "rule_subs_category_config",
    primaryKeys = ["subs_id", "category_key"],
)
data class RuleSubsCategoryConfigEntity(
    @ColumnInfo(name = "subs_id") val subsId: Long,
    @ColumnInfo(name = "category_key") val categoryKey: Int,
    @ColumnInfo(name = "enable") val enable: Boolean? = null,
)
