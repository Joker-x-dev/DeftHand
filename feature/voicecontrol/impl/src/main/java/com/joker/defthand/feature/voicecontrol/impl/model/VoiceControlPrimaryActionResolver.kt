package com.joker.defthand.feature.voicecontrol.impl.model

import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences

/**
 * 根据账号、权限、小窗偏好与目标应用推导主按钮动作。
 *
 * 判定顺序与页面按钮优先级一致：账号 → 无障碍 → 小窗高级权限 → 目标应用 → 开始操控。
 * 第一条命中的条件即决定主按钮动作。
 *
 * @param accountStatus 账号状态
 * @param accessibilityStatus 无障碍服务状态
 * @param privilegeStatus 高级权限状态
 * @param preferences 语音操控偏好
 * @param targetApp 当前解析到的目标应用，未选择或已失效时为 null
 * @return 主按钮动作
 * @author Joker.X
 */
internal fun resolveVoiceControlPrimaryAction(
    accountStatus: VoiceControlAccountStatus,
    accessibilityStatus: VoiceControlAccessibilityStatus,
    privilegeStatus: VoiceControlPrivilegeStatus,
    preferences: VoiceControlPreferences,
    targetApp: VoiceControlTargetApp?,
): VoiceControlPrimaryAction = when (accountStatus) {
    VoiceControlAccountStatus.UNAVAILABLE -> VoiceControlPrimaryAction.VIEW_REASON
    VoiceControlAccountStatus.NOT_LOGGED_IN -> VoiceControlPrimaryAction.LOGIN
    VoiceControlAccountStatus.EXPIRED -> VoiceControlPrimaryAction.RE_LOGIN
    VoiceControlAccountStatus.INELIGIBLE -> VoiceControlPrimaryAction.SWITCH_ACCOUNT
    VoiceControlAccountStatus.SIGNED_IN -> when (accessibilityStatus) {
        VoiceControlAccessibilityStatus.DISABLED -> VoiceControlPrimaryAction.REQUEST_ACCESSIBILITY
        VoiceControlAccessibilityStatus.DISCONNECTED -> VoiceControlPrimaryAction.WAIT_ACCESSIBILITY
        VoiceControlAccessibilityStatus.CONNECTED -> when {
            preferences.pipEnabled && privilegeStatus != VoiceControlPrivilegeStatus.CONNECTED ->
                VoiceControlPrimaryAction.REQUEST_PRIVILEGE

            preferences.pipEnabled && targetApp == null ->
                VoiceControlPrimaryAction.SELECT_TARGET_APP

            else -> VoiceControlPrimaryAction.START
        }
    }
}
