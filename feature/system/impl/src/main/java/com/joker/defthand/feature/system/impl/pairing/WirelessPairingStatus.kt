package com.joker.defthand.feature.system.impl.pairing

/**
 * 无线调试配对与连接状态。
 *
 * 状态由配对控制层根据特权服务的配对、连接结果维护，通知与界面据此展示当前阶段。
 *
 * @author Joker.X
 */
internal sealed interface WirelessPairingStatus {

    /** 尚未配对。 */
    data object NotPaired : WirelessPairingStatus

    /** 正在提交配对码。 */
    data object Pairing : WirelessPairingStatus

    /** 配对成功，正在发现连接服务并拉起特权服务。 */
    data object Connecting : WirelessPairingStatus

    /** 配对并连接成功，特权服务已连接。 */
    data object Running : WirelessPairingStatus

    /**
     * 配对或连接失败。
     *
     * @param message 失败原因
     * @param duringPairing 失败发生在提交配对码阶段，需要重新输入配对码
     * @param repairable 已连接状态失效，需要重新配对恢复
     */
    data class Failed(
        val message: String,
        val duringPairing: Boolean = false,
        val repairable: Boolean = false,
    ) : WirelessPairingStatus
}

/**
 * 计算修复过程中的有效状态。
 *
 * 重新配对时旧的已连接状态不再视为可用，避免通知误判为配对成功。
 *
 * @param status 当前状态
 * @param repairing 是否处于重新配对流程
 * @return 有效状态
 * @author Joker.X
 */
internal fun effectiveStatus(
    status: WirelessPairingStatus,
    repairing: Boolean,
): WirelessPairingStatus = when {
    repairing && status is WirelessPairingStatus.Running -> WirelessPairingStatus.NotPaired
    else -> status
}
