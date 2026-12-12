package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 界面切换记录表
 *
 * 顶层活动变化时批量写入，用于「界面日志」页面排查规则为何未命中。
 * 只保留最近若干条，超出上限后按时间淘汰。
 *
 * @param id 自增主键
 * @param ctime 记录时间
 * @param appId 应用包名
 * @param activityId 界面名
 * @author Joker.X
 */
@Entity(tableName = "rule_activity_log")
data class RuleActivityLogEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Int = 0,
    @ColumnInfo(name = "ctime") val ctime: Long,
    @ColumnInfo(name = "app_id") val appId: String,
    @ColumnInfo(name = "activity_id") val activityId: String? = null,
)
