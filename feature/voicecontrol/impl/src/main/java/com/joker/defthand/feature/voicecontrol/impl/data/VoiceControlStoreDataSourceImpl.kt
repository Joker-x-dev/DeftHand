package com.joker.defthand.feature.voicecontrol.impl.data

import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import javax.inject.Inject

/**
 * 基于 MMKV 的语音操控偏好数据源。
 *
 * 每个偏好使用独立键名持久化；操作反馈缺键时默认开启，其余开关缺键默认关闭。
 *
 * @author Joker.X
 */
internal class VoiceControlStoreDataSourceImpl @Inject constructor() : VoiceControlStoreDataSource {

    private companion object {
        /** MMKV 键名：小窗打开开关。 */
        const val KEY_PIP_ENABLED = "voice_control_pip_enabled"

        /** MMKV 键名：目标应用包名。 */
        const val KEY_TARGET_APP_PACKAGE = "voice_control_target_app_package"

        /** MMKV 键名：允许在小窗内手动操作。 */
        const val KEY_MANUAL_OPERATE_ENABLED = "voice_control_manual_operate_enabled"

        /** MMKV 键名：操作反馈开关。 */
        const val KEY_FEEDBACK_ENABLED = "voice_control_feedback_enabled"
    }

    override fun readPreferences(): VoiceControlPreferences = VoiceControlPreferences(
        pipEnabled = MMKVUtils.getBoolean(KEY_PIP_ENABLED, false),
        targetAppPackage = MMKVUtils.getString(KEY_TARGET_APP_PACKAGE, ""),
        manualOperateEnabled = MMKVUtils.getBoolean(KEY_MANUAL_OPERATE_ENABLED, false),
        feedbackEnabled = MMKVUtils.getBoolean(KEY_FEEDBACK_ENABLED, true),
    )

    override fun writePipEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_PIP_ENABLED, enabled)
    }

    override fun writeTargetAppPackage(packageName: String) {
        MMKVUtils.putString(KEY_TARGET_APP_PACKAGE, packageName)
    }

    override fun writeManualOperateEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_MANUAL_OPERATE_ENABLED, enabled)
    }

    override fun writeFeedbackEnabled(enabled: Boolean) {
        MMKVUtils.putBoolean(KEY_FEEDBACK_ENABLED, enabled)
    }
}
