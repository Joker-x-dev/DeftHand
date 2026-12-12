package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.api.model.AiIslandCameraPosition
import com.joker.defthand.feature.ai.api.model.AiIslandConfig
import com.joker.defthand.feature.ai.impl.state.AiIslandConfigState
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * 灵动岛设置页 ViewModel。
 *
 * 读写进程级 [AiIslandConfigState]（MMKV 持久化），并对其数值项做范围收敛。
 *
 * @author Joker.X
 */
@HiltViewModel
class AiIslandSettingsViewModel @Inject constructor() : BaseViewModel() {

    /** 当前灵动岛配置。 */
    val config: StateFlow<AiIslandConfig> = AiIslandConfigState.config

    /**
     * 更新摄像头位置。
     *
     * @param value 位置
     * @author Joker.X
     */
    fun onCameraPositionChange(value: AiIslandCameraPosition) =
        AiIslandConfigState.update { it.copy(cameraPosition = value) }

    /**
     * 更新水平偏移。
     *
     * @param value 偏移（dp）
     * @author Joker.X
     */
    fun onOffsetXChange(value: Int) =
        AiIslandConfigState.update { it.copy(offsetXDp = value.coerceIn(AiIslandConfig.OFFSET_X_RANGE)) }

    /**
     * 更新顶部边距。
     *
     * @param value 边距（dp）
     * @author Joker.X
     */
    fun onOffsetYChange(value: Int) =
        AiIslandConfigState.update { it.copy(offsetYDp = value.coerceIn(AiIslandConfig.OFFSET_Y_RANGE)) }

    /**
     * 更新胶囊宽度。
     *
     * @param value 宽度（dp）
     * @author Joker.X
     */
    fun onWidthChange(value: Int) =
        AiIslandConfigState.update { it.copy(widthDp = value.coerceIn(AiIslandConfig.WIDTH_RANGE)) }

    /**
     * 更新挖孔让位宽度。
     *
     * @param value 宽度（dp）
     * @author Joker.X
     */
    fun onCameraGapChange(value: Int) =
        AiIslandConfigState.update { it.copy(cameraGapDp = value.coerceIn(AiIslandConfig.CAMERA_GAP_RANGE)) }

    /**
     * 更新胶囊高度。
     *
     * @param value 高度（dp）
     * @author Joker.X
     */
    fun onHeightChange(value: Int) =
        AiIslandConfigState.update { it.copy(heightDp = value.coerceIn(AiIslandConfig.HEIGHT_RANGE)) }

    /**
     * 更新胶囊圆角。
     *
     * @param value 圆角（dp）
     * @author Joker.X
     */
    fun onCornerChange(value: Int) =
        AiIslandConfigState.update { it.copy(cornerDp = value.coerceIn(AiIslandConfig.CORNER_RANGE)) }

    /**
     * 恢复默认配置。
     *
     * @author Joker.X
     */
    fun onReset() = AiIslandConfigState.reset()
}
