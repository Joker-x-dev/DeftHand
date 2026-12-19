package com.joker.defthand.feature.voicecontrol.api.repository

import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import kotlinx.coroutines.flow.StateFlow

/**
 * 语音操控偏好仓库。
 *
 * 对外暴露只读偏好流与业务语义的写入入口，数据源与存储键由实现层持有。
 *
 * @author Joker.X
 */
interface VoiceControlPreferencesRepository {

    /** 当前语音操控偏好快照。 */
    val preferences: StateFlow<VoiceControlPreferences>

    /**
     * 更新小窗打开开关。
     *
     * @param enabled 是否打开小窗
     */
    fun setPipEnabled(enabled: Boolean)

    /**
     * 更新小窗目标应用。
     *
     * @param packageName 目标应用包名，传空字符串表示清除选择
     */
    fun setTargetApp(packageName: String)

    /**
     * 更新允许在小窗内手动操作开关。
     *
     * @param enabled 是否允许在小窗内手动操作
     */
    fun setManualOperateEnabled(enabled: Boolean)

    /**
     * 更新操作反馈开关。
     *
     * @param enabled 是否启用操作反馈
     */
    fun setFeedbackEnabled(enabled: Boolean)
}
