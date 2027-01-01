package com.joker.defthand.feature.voicecontrol.impl.runtime

import com.joker.defthand.core.permission.Capability
import com.joker.defthand.core.permission.CapabilityState
import com.joker.defthand.core.permission.PermissionMode

/** 语音操控通道的授权范围，屏幕采集令牌独立按次申请。 */
internal object VoiceControlPermissions {
    /** 主屏音频采集与无障碍输入。 */
    private val mainScreen = listOf(Capability.A11Y, Capability.MICROPHONE)

    /** 小窗额外依赖虚拟屏执行身份和系统悬浮窗。 */
    private val window = (mainScreen + PermissionMode.PIP.required).distinct()

    /**
     * 获取会话的必需能力。
     * @param pip 是否使用小窗
     * @return 所选通道的完整要求
     */
    fun required(pip: Boolean): List<Capability> = if (pip) window else mainScreen

    /**
     * 即时复核运行条件。
     * @param pip 是否使用小窗
     * @return 所有必需能力均已就绪时为真
     */
    fun ready(pip: Boolean): Boolean = required(pip).all(CapabilityState::isGranted)
}
