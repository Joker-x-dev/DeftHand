package com.joker.defthand.feature.rule.api.model

import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogEntry

/**
 * 悬浮窗实时事件条目。
 *
 * @param id 自增标识，用于列表稳定键，避免同一毫秒多条事件产生重复键
 * @param log 事件日志
 * @author Joker.X
 */
data class LiveEvent(
    val id: Long,
    val log: RuleA11yEventLogEntry,
)
