package com.joker.defthand.feature.ai.impl.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 灵动岛设置页预览形态。
 *
 * @author Joker.X
 */
enum class AiIslandPreviewMode {
    /** 收起胶囊。 */
    COLLAPSED,

    /** 展开卡片。 */
    EXPANDED,

    /** 危险确认。 */
    CONFIRM,
}

/**
 * 灵动岛设置页预览状态。
 *
 * 进入设置页时置为启用，令灵动岛悬浮窗在应用前台也真实悬浮在顶部摄像头位置，方便边调边看；
 * 离开设置页时关闭。模式用于切换预览形态。
 *
 * @author Joker.X
 */
object AiIslandPreviewState {

    private val _active = MutableStateFlow(false)

    /** 是否处于设置页预览。 */
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val _mode = MutableStateFlow(AiIslandPreviewMode.COLLAPSED)

    /** 预览形态。 */
    val mode: StateFlow<AiIslandPreviewMode> = _mode.asStateFlow()

    /** 开始预览。 */
    fun start() {
        _active.value = true
    }

    /** 结束预览。 */
    fun stop() {
        _active.value = false
        _mode.value = AiIslandPreviewMode.COLLAPSED
    }

    /**
     * 切换预览形态。
     *
     * @param mode 形态
     * @author Joker.X
     */
    fun setMode(mode: AiIslandPreviewMode) {
        _mode.value = mode
    }
}
