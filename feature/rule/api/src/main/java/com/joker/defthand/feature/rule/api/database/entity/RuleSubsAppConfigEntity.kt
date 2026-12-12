package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity

/**
 * 订阅内单个应用的启用配置。
 *
 * 应用在订阅中默认按安装状态自动生效，本表只记录用户显式覆盖的启用状态。
 *
 * @param subsId 订阅 ID
 * @param appId 应用包名
 * @param enable 用户设置的启用状态
 * @author Joker.X
 */
@Entity(
    tableName = "rule_subs_app_config",
    primaryKeys = ["subs_id", "app_id"],
)
data class RuleSubsAppConfigEntity(
    @ColumnInfo(name = "subs_id") val subsId: Long,
    @ColumnInfo(name = "app_id") val appId: String,
    @ColumnInfo(name = "enable") val enable: Boolean,
)
