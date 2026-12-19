package com.joker.defthand.feature.voicecontrol.impl.data

import com.joker.defthand.feature.voicecontrol.api.model.VoiceControlPreferences
import com.joker.defthand.feature.voicecontrol.api.repository.VoiceControlPreferencesRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 语音操控偏好仓库实现。
 *
 * 进程内以 [MutableStateFlow] 持有最新偏好，每次写入先落盘再更新状态流，
 * 保证页面开关、持久化结果与后续会话读取保持一致。
 *
 * @param dataSource 语音操控本地偏好数据源
 * @author Joker.X
 */
@Singleton
internal class VoiceControlPreferencesRepositoryImpl @Inject constructor(
    private val dataSource: VoiceControlStoreDataSource,
) : VoiceControlPreferencesRepository {

    /** 偏好可变状态源，初始值来自本地存储。 */
    private val mutablePreferences = MutableStateFlow(dataSource.readPreferences())

    /** 当前语音操控偏好快照。 */
    override val preferences: StateFlow<VoiceControlPreferences> = mutablePreferences.asStateFlow()

    override fun setPipEnabled(enabled: Boolean) {
        dataSource.writePipEnabled(enabled)
        mutablePreferences.update { it.copy(pipEnabled = enabled) }
    }

    override fun setTargetApp(packageName: String) {
        dataSource.writeTargetAppPackage(packageName)
        mutablePreferences.update { it.copy(targetAppPackage = packageName) }
    }

    override fun setManualOperateEnabled(enabled: Boolean) {
        dataSource.writeManualOperateEnabled(enabled)
        mutablePreferences.update { it.copy(manualOperateEnabled = enabled) }
    }

    override fun setFeedbackEnabled(enabled: Boolean) {
        dataSource.writeFeedbackEnabled(enabled)
        mutablePreferences.update { it.copy(feedbackEnabled = enabled) }
    }
}
