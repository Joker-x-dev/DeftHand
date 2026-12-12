package com.joker.defthand.feature.rule.api.model

/**
 * 无障碍事件记录展示行
 *
 * @param id 记录主键
 * @param eventType 事件类型常量
 * @param appName 应用名称
 * @param className 事件节点类名
 * @param text 事件文本
 * @param ctime 记录时间
 * @author Joker.X
 */
data class RuleA11yEventLogRow(
    val id: Long,
    val eventType: Int,
    val appName: String,
    val className: String?,
    val text: String?,
    val ctime: Long,
)
