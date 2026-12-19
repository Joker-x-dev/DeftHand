package com.joker.defthand.feature.voicecontrol.impl.preview

import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import com.joker.defthand.feature.voicecontrol.impl.model.VoiceControlTargetApp

/**
 * 语音操控页面预览数据。
 *
 * 供 Compose Preview 构造小窗展开、未授权等固定状态，不发起真实请求。
 *
 * @author Joker.X
 */
internal object VoiceControlPreviewData {

    /** 预览用可选目标应用列表。 */
    val targetApps: List<VoiceControlTargetApp> = listOf(
        VoiceControlTargetApp(packageName = "com.android.notes", name = "便签"),
        VoiceControlTargetApp(packageName = "com.tencent.mm", name = "微信"),
        VoiceControlTargetApp(packageName = "tv.danmaku.bili", name = "哔哩哔哩"),
    )

    /** 预览用已选目标应用。 */
    val selectedTargetApp: VoiceControlTargetApp = targetApps.first()

    /** 小窗展开并已选择目标应用的偏好。 */
    val pipEnabledPreferences: VoiceControlPreferences = VoiceControlPreferences(
        pipEnabled = true,
        targetAppPackage = selectedTargetApp.packageName,
        manualOperateEnabled = false,
        feedbackEnabled = true,
    )

    /** 默认偏好：小窗关闭、操作反馈开启。 */
    val defaultPreferences: VoiceControlPreferences = VoiceControlPreferences()
}
