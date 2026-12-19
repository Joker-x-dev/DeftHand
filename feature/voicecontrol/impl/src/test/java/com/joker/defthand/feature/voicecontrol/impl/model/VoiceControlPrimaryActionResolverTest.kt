package com.joker.defthand.feature.voicecontrol.impl.model

import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import kotlin.test.assertEquals
import org.junit.Test

/**
 * 主按钮动作推导测试。
 *
 * 锁定账号、无障碍、小窗权限与目标应用的判定顺序，避免按钮文案与实际阻塞条件错位。
 */
class VoiceControlPrimaryActionResolverTest {

    private val targetApp = VoiceControlTargetApp("com.android.notes", "便签")

    @Test
    fun `账号不可用时优先查看原因`() {
        val action = resolveVoiceControlPrimaryAction(
            accountStatus = VoiceControlAccountStatus.UNAVAILABLE,
            accessibilityStatus = VoiceControlAccessibilityStatus.DISABLED,
            privilegeStatus = VoiceControlPrivilegeStatus.UNAVAILABLE,
            preferences = VoiceControlPreferences(pipEnabled = true),
            targetApp = null,
        )
        assertEquals(VoiceControlPrimaryAction.VIEW_REASON, action)
    }

    @Test
    fun `已登录时依次检查无障碍与小窗权限`() {
        val accessibilityDisabled = resolveVoiceControlPrimaryAction(
            accountStatus = VoiceControlAccountStatus.SIGNED_IN,
            accessibilityStatus = VoiceControlAccessibilityStatus.DISABLED,
            privilegeStatus = VoiceControlPrivilegeStatus.UNAVAILABLE,
            preferences = VoiceControlPreferences(),
            targetApp = null,
        )
        assertEquals(VoiceControlPrimaryAction.REQUEST_ACCESSIBILITY, accessibilityDisabled)

        val privilegeRequired = resolveVoiceControlPrimaryAction(
            accountStatus = VoiceControlAccountStatus.SIGNED_IN,
            accessibilityStatus = VoiceControlAccessibilityStatus.CONNECTED,
            privilegeStatus = VoiceControlPrivilegeStatus.UNAVAILABLE,
            preferences = VoiceControlPreferences(pipEnabled = true),
            targetApp = null,
        )
        assertEquals(VoiceControlPrimaryAction.REQUEST_PRIVILEGE, privilegeRequired)
    }

    @Test
    fun `小窗已授权但未选应用时要求选择目标`() {
        val action = resolveVoiceControlPrimaryAction(
            accountStatus = VoiceControlAccountStatus.SIGNED_IN,
            accessibilityStatus = VoiceControlAccessibilityStatus.CONNECTED,
            privilegeStatus = VoiceControlPrivilegeStatus.CONNECTED,
            preferences = VoiceControlPreferences(pipEnabled = true),
            targetApp = null,
        )
        assertEquals(VoiceControlPrimaryAction.SELECT_TARGET_APP, action)
    }

    @Test
    fun `条件齐备时进入开始操控`() {
        val mainScreen = resolveVoiceControlPrimaryAction(
            accountStatus = VoiceControlAccountStatus.SIGNED_IN,
            accessibilityStatus = VoiceControlAccessibilityStatus.CONNECTED,
            privilegeStatus = VoiceControlPrivilegeStatus.UNAVAILABLE,
            preferences = VoiceControlPreferences(pipEnabled = false),
            targetApp = null,
        )
        assertEquals(VoiceControlPrimaryAction.START, mainScreen)

        val pip = resolveVoiceControlPrimaryAction(
            accountStatus = VoiceControlAccountStatus.SIGNED_IN,
            accessibilityStatus = VoiceControlAccessibilityStatus.CONNECTED,
            privilegeStatus = VoiceControlPrivilegeStatus.CONNECTED,
            preferences = VoiceControlPreferences(pipEnabled = true),
            targetApp = targetApp,
        )
        assertEquals(VoiceControlPrimaryAction.START, pip)
    }
}
