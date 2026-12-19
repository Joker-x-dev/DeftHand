package com.joker.defthand.feature.voicecontrol.impl.data

import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences

/**
 * 语音操控本地偏好数据源。
 *
 * 使用独立存储键保存语音操控的小窗、目标应用、手动操作与反馈偏好，
 * 不读写 AI 模式原有小窗开关。
 *
 * @author Joker.X
 */
internal interface VoiceControlStoreDataSource {

    /**
     * 读取全部语音操控偏好。
     *
     * @return 语音操控偏好快照
     */
    fun readPreferences(): VoiceControlPreferences

    /**
     * 写入小窗打开开关。
     *
     * @param enabled 是否打开小窗
     */
    fun writePipEnabled(enabled: Boolean)

    /**
     * 写入目标应用包名。
     *
     * @param packageName 目标应用包名，空字符串表示未选择
     */
    fun writeTargetAppPackage(packageName: String)

    /**
     * 写入允许在小窗内手动操作开关。
     *
     * @param enabled 是否允许手动操作
     */
    fun writeManualOperateEnabled(enabled: Boolean)

    /**
     * 写入操作反馈开关。
     *
     * @param enabled 是否启用操作反馈
     */
    fun writeFeedbackEnabled(enabled: Boolean)
}
