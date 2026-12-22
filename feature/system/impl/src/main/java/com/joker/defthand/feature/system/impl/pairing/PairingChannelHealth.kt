package com.joker.defthand.feature.system.impl.pairing

/**
 * 配对通知渠道健康状态。
 *
 * @author Joker.X
 */
internal enum class PairingChannelHealth {

    /** 渠道正常，可正常提醒。 */
    Ready,

    /** 渠道重要性被系统或用户降低。 */
    Lowered,

    /** 渠道被关闭。 */
    Off,
}
