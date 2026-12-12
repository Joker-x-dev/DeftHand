package com.joker.defthand.feature.launch.impl.viewmodel

import android.content.Context
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.launch.api.repository.LaunchStoreRepository
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.feature.launch.impl.model.GuidePageData
import com.joker.defthand.feature.launch.impl.model.GuidePageProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 引导页开场动画阶段
 *
 * 以 Lottie 帧号划分阶段，驱动内容层淡入、跳过按钮出现与动画层退场。
 *
 * @author Joker.X
 */
sealed class GuideAnimationPhase {

    /**
     * Lottie 动画播放中，引导页内容保持隐藏
     */
    data object LottiePlaying : GuideAnimationPhase()

    /**
     * 引导页内容与 Lottie 动画交叉淡入
     */
    data object CrossFading : GuideAnimationPhase()

    /**
     * 动画层向顶部移动并淡出
     */
    data object LottieFadingOut : GuideAnimationPhase()

    /**
     * 动画层已到达顶部并停留
     */
    data object LottieAtTop : GuideAnimationPhase()

    /**
     * 动画结束，仅显示引导页内容
     */
    data object Completed : GuideAnimationPhase()
}

/**
 * 引导页 ViewModel
 *
 * @param context 应用上下文，用于解析引导页文案资源
 * @param launchStoreRepository 启动流程本地存储仓库，用于写回引导页已展示标记
 * @author Joker.X
 */
@HiltViewModel
class GuideViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val launchStoreRepository: LaunchStoreRepository,
) : BaseViewModel() {

    // 引导页数据
    val guidePages: List<GuidePageData> = GuidePageProvider.getGuidePages(context)

    // 当前页面索引
    private val _currentPageIndex = MutableStateFlow(0)
    val currentPageIndex: StateFlow<Int> = _currentPageIndex.asStateFlow()

    // 开场动画阶段
    private val _animationPhase = MutableStateFlow<GuideAnimationPhase>(GuideAnimationPhase.LottiePlaying)
    val animationPhase: StateFlow<GuideAnimationPhase> = _animationPhase.asStateFlow()

    // Lottie 当前帧号，用于内容淡入与动画层位移
    private val _lottieFrame = MutableStateFlow(0)
    val lottieFrame: StateFlow<Int> = _lottieFrame.asStateFlow()

    // 开场动画核心阶段是否结束，决定跳过按钮是否可见
    private val _isAnimationCompleted = MutableStateFlow(false)
    val isAnimationCompleted: StateFlow<Boolean> = _isAnimationCompleted.asStateFlow()

    /**
     * 更新当前页面索引
     *
     * @param index 页面索引
     * @author Joker.X
     */
    fun updatePageIndex(index: Int) {
        _currentPageIndex.value = index
    }

    /**
     * 更新 Lottie 播放进度并推进动画阶段
     *
     * @param frame 当前帧号
     * @param totalFrames 动画总帧数
     * @author Joker.X
     */
    fun updateLottieProgress(frame: Int, totalFrames: Int) {
        _lottieFrame.value = frame
        _animationPhase.value = when {
            // 开场片段：仅播放动画
            frame < CROSS_FADE_START_FRAME -> GuideAnimationPhase.LottiePlaying
            // 交叉片段：内容淡入、动画上移
            frame < SKIP_BUTTON_VISIBLE_FRAME -> GuideAnimationPhase.CrossFading
            // 退场片段：动画层淡出
            frame < totalFrames -> GuideAnimationPhase.LottieFadingOut
            else -> GuideAnimationPhase.Completed
        }
        if (frame >= SKIP_BUTTON_VISIBLE_FRAME) {
            _isAnimationCompleted.value = true
        }
    }

    /**
     * 处理下一页按钮点击事件
     *
     * @return true 表示需要切换到下一页，false 表示已到最后一页并已开始体验
     * @author Joker.X
     */
    fun handleNextClick(): Boolean {
        return if (isLastPage()) {
            closeGuide()
            false
        } else {
            true
        }
    }

    /**
     * 获取下一页索引
     *
     * @return 下一页索引，已到最后一页时返回当前索引
     * @author Joker.X
     */
    fun getNextPageIndex(): Int {
        val nextIndex = _currentPageIndex.value + 1
        return if (nextIndex < guidePages.size) nextIndex else _currentPageIndex.value
    }

    /**
     * 跳过引导页，关闭当前页面
     *
     * @author Joker.X
     */
    fun skipGuide() {
        closeGuide()
    }

    /**
     * 关闭引导页
     *
     * 引导页以压栈方式打开，关闭后回到打开它的页面，不参与栈底切换；
     * 关闭即视为已展示，写回标记后下次启动不再出现。
     *
     * @author Joker.X
     */
    private fun closeGuide() {
        viewModelScope.launch {
            launchStoreRepository.markGuideShown()
            navigateBack()
        }
    }

    /**
     * 是否为最后一页
     *
     * @return true 表示当前停留在最后一页
     * @author Joker.X
     */
    fun isLastPage(): Boolean {
        return _currentPageIndex.value == guidePages.size - 1
    }

    private companion object {

        /**
         * 引导页内容开始淡入的帧号
         */
        const val CROSS_FADE_START_FRAME = 200

        /**
         * 跳过按钮出现、动画层开始退场的帧号
         */
        const val SKIP_BUTTON_VISIBLE_FRAME = 300
    }
}
