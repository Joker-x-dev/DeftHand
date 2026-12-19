package com.joker.defthand.feature.voicecontrol.api.model

/**
 * 语音操控本地偏好。
 *
 * 语音操控拥有独立的持久化键，不复用也不修改 AI 模式的小窗偏好。
 *
 * @param pipEnabled 小窗打开开关，默认关闭
 * @param targetAppPackage 目标应用包名，仅小窗开启时生效，为空表示未选择
 * @param manualOperateEnabled 允许在小窗内手动操作，默认关闭
 * @param feedbackEnabled 操作反馈开关，默认开启
 * @author Joker.X
 */
data class VoiceControlPreferences(
    val pipEnabled: Boolean = false,
    val targetAppPackage: String = "",
    val manualOperateEnabled: Boolean = false,
    val feedbackEnabled: Boolean = true,
)
