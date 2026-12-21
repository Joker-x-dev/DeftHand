package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

/**
 * Skydive 协议计时参数。
 *
 * @property skydiveHoldMs 手势与修饰键保持上限
 * @property doubleTapGapMs 双击最小间隔
 * @property doubleTapLimitMs 双击有效窗口
 * @property skydiveHandshakeMs 信令与输入回执超时
 * @property skydiveCallMs 会话调用预算
 * @property announcementMs 覆盖层公告展示时长
 * @author Joker.X
 */
internal data class SkydiveTiming(
    val skydiveHoldMs: Long = 10_000,
    val doubleTapGapMs: Long = 60,
    val doubleTapLimitMs: Long = 220,
    val skydiveHandshakeMs: Long = 15_000,
    val skydiveCallMs: Long = 600_000,
    val announcementMs: Long = 6_500,
)
