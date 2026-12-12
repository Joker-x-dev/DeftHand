package com.joker.defthand.feature.launch.impl.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.launch.impl.R
import com.joker.defthand.feature.launch.impl.model.GuidePageData
import com.joker.defthand.feature.launch.impl.viewmodel.GuideAnimationPhase
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 引导页静态预览数据
 *
 * 预览不解析字符串资源，直接给出与线上文案一致的静态页面与动画状态。
 *
 * @author Joker.X
 */

/**
 * 引导页四页静态数据，插画复用正式资源
 */
val previewGuidePages: List<GuidePageData> = listOf(
    GuidePageData(
        title = "说一句，妙手替你点完",
        description = "想做什么说一句，看屏幕、拆步骤、替你点完。模型就在手机里跑，断网也能用，屏幕内容不上传。",
        image = CoreRes.drawable.img_guide_ai,
    ),
    GuidePageData(
        title = "界面一变，规则就接手",
        description = "弹窗、重复提醒，冒出来就自动处理。条件动作自己搭，也能直接套用别人写好的规则。",
        image = CoreRes.drawable.img_guide_rule,
    ),
    GuidePageData(
        title = "录一遍，以后不用再点",
        description = "任意 App 里录下点击和滑动，存好就能反复回放。快慢可调，每一步点在哪都看得见。",
        image = CoreRes.drawable.img_guide_record,
    ),
    GuidePageData(
        title = "别人调好的，拿来就用",
        description = "市场里有别人调好的录制和规则，看中就直接加上。自己调顺手的，也能分享出去。",
        image = CoreRes.drawable.img_guide_market,
    ),
)

/**
 * 引导页内容预览输入
 *
 * @param guidePages 引导页数据
 * @param currentPageIndex 当前页面索引
 * @param isLastPage 是否为最后一页
 * @param animationPhase 开场动画阶段
 * @param lottieFrame Lottie 帧号
 * @param isAnimationCompleted 开场动画核心阶段是否结束
 * @author Joker.X
 */
data class GuidePreviewData(
    val guidePages: List<GuidePageData> = emptyList(),
    val currentPageIndex: Int = 0,
    val isLastPage: Boolean = false,
    val animationPhase: GuideAnimationPhase = GuideAnimationPhase.Completed,
    val lottieFrame: Int = 0,
    val isAnimationCompleted: Boolean = true,
)

/**
 * 引导页首屏：动画已结束、停留在第一页
 */
val previewGuideFirstPage = GuidePreviewData(
    guidePages = previewGuidePages,
    isLastPage = false,
)

/**
 * 引导页末页：按钮切换为「开始体验」
 */
val previewGuideLastPage = GuidePreviewData(
    guidePages = previewGuidePages,
    currentPageIndex = previewGuidePages.lastIndex,
    isLastPage = true,
)

/**
 * 引导页预览数据提供者
 *
 * 覆盖首屏与末页两种状态，校验按钮文案、宽度与指示器的差异。
 *
 * @author Joker.X
 */
class GuidePreviewDataProvider : PreviewParameterProvider<GuidePreviewData> {

    /**
     * 首屏与末页两组稳定输入
     */
    override val values: Sequence<GuidePreviewData>
        get() = sequenceOf(
            previewGuideFirstPage,
            previewGuideLastPage,
        )
}
