package com.joker.defthand.feature.voicecontrol.impl.state

/**
 * 语音操控页面阶段。
 *
 * 只表达页面处于加载还是就绪阶段，账号、权限、偏好与目标应用属于独立业务数据。
 *
 * @author Joker.X
 */
internal sealed interface VoiceControlUiState {

    /** 页面数据准备中。 */
    data object Loading : VoiceControlUiState

    /** 页面已就绪。 */
    data object Ready : VoiceControlUiState
}
