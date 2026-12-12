package com.joker.defthand.core.ui.component.state

import androidx.annotation.StringRes
import com.joker.defthand.core.ui.R

/**
 * 执行通道状态。
 *
 * @author Joker.X
 */
enum class EngineChannelState {
    /** 已开启。 */
    ENABLED,

    /** 已连接。 */
    CONNECTED,

    /** 未连接。 */
    DISCONNECTED,

    /** 未授权。 */
    UNAUTHORIZED,

    /** 已授予。 */
    GRANTED,
}

/**
 * 执行通道状态对应的状态文案。
 *
 * @return 状态文案资源 ID
 * @author Joker.X
 */
fun EngineChannelState.labelResId(): Int = when (this) {
    EngineChannelState.ENABLED -> R.string.engine_state_enabled
    EngineChannelState.CONNECTED -> R.string.engine_state_connected
    EngineChannelState.DISCONNECTED -> R.string.engine_state_disconnected
    EngineChannelState.UNAUTHORIZED -> R.string.engine_state_unauthorized
    EngineChannelState.GRANTED -> R.string.engine_state_granted
}

/**
 * 执行通道状态对应的显示语义。
 *
 * @return 状态语义
 * @author Joker.X
 */
fun EngineChannelState.tone(): StatusTone = when (this) {
    EngineChannelState.ENABLED,
    EngineChannelState.CONNECTED,
    EngineChannelState.GRANTED -> StatusTone.SUCCESS
    EngineChannelState.DISCONNECTED -> StatusTone.WARNING
    EngineChannelState.UNAUTHORIZED -> StatusTone.MUTED
}

/**
 * 执行通道条目。
 *
 * @param titleResId 通道名称资源 ID
 * @param summaryResId 通道说明资源 ID
 * @param state 通道当前状态
 * @author Joker.X
 */
data class EngineChannelInfo(
    @StringRes val titleResId: Int,
    @StringRes val summaryResId: Int,
    val state: EngineChannelState,
)
