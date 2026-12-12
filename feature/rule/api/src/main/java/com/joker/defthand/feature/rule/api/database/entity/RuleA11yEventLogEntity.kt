package com.joker.defthand.feature.rule.api.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 无障碍事件日志表
 *
 * 记录无障碍服务收到的原始事件，用于排查「规则为什么没有命中」这类问题。
 * 事件量大，仅在用户开启开关时写入，并按数量上限淘汰。
 *
 * @param id 自增主键
 * @param ctime 事件时间
 * @param eventType 事件类型，取值见 `AccessibilityEvent` 的类型常量
 * @param appId 事件来源应用包名
 * @param className 事件节点类名
 * @param text 事件文本，超长会被截断
 * @author Joker.X
 */
@Entity(tableName = "rule_a11y_event_log")
data class RuleA11yEventLogEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "id") val id: Long = 0,
    @ColumnInfo(name = "ctime") val ctime: Long,
    @ColumnInfo(name = "event_type") val eventType: Int,
    @ColumnInfo(name = "app_id") val appId: String,
    @ColumnInfo(name = "class_name") val className: String? = null,
    @ColumnInfo(name = "desc") val desc: String? = null,
    @ColumnInfo(name = "text") val text: String? = null,
)
