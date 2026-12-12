package com.joker.defthand.feature.launch.impl.view

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.launch.impl.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.CenterBox
import com.joker.defthand.core.designsystem.component.CenterColumn
import com.joker.defthand.core.designsystem.component.CenterRow
import com.joker.defthand.core.designsystem.component.FullScreenBox
import com.joker.defthand.core.designsystem.component.FullScreenColumn
import com.joker.defthand.core.designsystem.component.SpaceBetweenRow
import com.joker.defthand.core.designsystem.component.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.component.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.component.SpaceVerticalXXLarge
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXXLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.feature.launch.impl.preview.GuidePreviewData
import com.joker.defthand.feature.launch.impl.preview.GuidePreviewDataProvider
import com.joker.defthand.feature.launch.impl.model.GuidePageData
import com.joker.defthand.feature.launch.impl.viewmodel.GuideAnimationPhase
import com.joker.defthand.feature.launch.impl.viewmodel.GuideViewModel
import kotlinx.coroutines.launch
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import io.github.suqi8.coui.kmp.basic.TextButton
import io.github.suqi8.coui.kmp.squircle.squircleBackground
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner
import io.github.suqi8.coui.kmp.theme.COUITheme

/**
 * 引导页单个页面插画尺寸
 */
private val GuideImageSize = 300.dp

/**
 * Lottie 开场动画尺寸
 */
private val GuideLottieSize = 200.dp

/**
 * 开场动画层上移到顶部的位移距离
 */
private const val GuideLottieOffsetDistance = -360

/**
 * 指示器选中态宽度
 */
private val IndicatorSelectedWidth = 24.dp

/**
 * 指示器未选中态宽度
 */
private val IndicatorDotWidth = 8.dp

/**
 * 引导页路由
 *
 * 注入引导页 ViewModel，收集页面索引与开场动画状态并转发用户事件。
 *
 * @param viewModel 引导页 ViewModel
 * @author Joker.X
 */
@Composable
internal fun GuideRoute(
    viewModel: GuideViewModel = hiltViewModel(),
) {
    // 翻页动画协程作用域
    val scope = rememberCoroutineScope()
    // 当前页面索引
    val currentPageIndex by viewModel.currentPageIndex.collectAsState()
    // 开场动画阶段
    val animationPhase by viewModel.animationPhase.collectAsState()
    // Lottie 当前帧号
    val lottieFrame by viewModel.lottieFrame.collectAsState()
    // 开场动画核心阶段是否结束
    val isAnimationCompleted by viewModel.isAnimationCompleted.collectAsState()

    GuideScreen(
        guidePages = viewModel.guidePages,
        currentPageIndex = currentPageIndex,
        isLastPage = viewModel.isLastPage(),
        animationPhase = animationPhase,
        lottieFrame = lottieFrame,
        isAnimationCompleted = isAnimationCompleted,
        onPageChanged = viewModel::updatePageIndex,
        onNextClick = { pagerState ->
            // 非末页时切换到下一页，末页时由 ViewModel 结束引导流程
            if (viewModel.handleNextClick()) {
                val nextPage = viewModel.getNextPageIndex()
                scope.launch {
                    pagerState.animateScrollToPage(nextPage)
                }
            }
        },
        onSkipClick = viewModel::skipGuide,
        onLottieProgressUpdate = viewModel::updateLottieProgress,
    )
}

/**
 * 引导页界面
 *
 * @param guidePages 引导页数据列表
 * @param currentPageIndex 当前页面索引
 * @param isLastPage 是否为最后一页
 * @param animationPhase 开场动画阶段
 * @param lottieFrame Lottie 当前帧号
 * @param isAnimationCompleted 开场动画核心阶段是否结束
 * @param onPageChanged 页面变化回调
 * @param onNextClick 下一页按钮点击回调
 * @param onSkipClick 跳过按钮点击回调
 * @param onLottieProgressUpdate Lottie 进度更新回调
 * @author Joker.X
 */
@Composable
internal fun GuideScreen(
    guidePages: List<GuidePageData> = emptyList(),
    currentPageIndex: Int = 0,
    isLastPage: Boolean = false,
    animationPhase: GuideAnimationPhase = GuideAnimationPhase.Completed,
    lottieFrame: Int = 0,
    isAnimationCompleted: Boolean = true,
    onPageChanged: (Int) -> Unit = {},
    onNextClick: (PagerState) -> Unit = {},
    onSkipClick: () -> Unit = {},
    onLottieProgressUpdate: (Int, Int) -> Unit = { _, _ -> },
) {
    // 分页器以当前索引作为初始页，页数跟随数据源
    val pagerState = rememberPagerState(initialPage = currentPageIndex) {
        guidePages.size
    }

    LaunchedEffect(pagerState) {
        // 滑动与按钮翻页统一回写到 ViewModel，保证指示器与按钮文案同步
        snapshotFlow { pagerState.currentPage }.collect { page ->
            onPageChanged(page)
        }
    }

    AppScaffold(
        topBar = null,
        showBackIcon = false,
        backgroundColor = COUITheme.colorScheme.surface,
    ) {
        GuideContentView(
            guidePages = guidePages,
            currentPageIndex = currentPageIndex,
            isLastPage = isLastPage,
            pagerState = pagerState,
            animationPhase = animationPhase,
            lottieFrame = lottieFrame,
            isAnimationCompleted = isAnimationCompleted,
            onNextClick = onNextClick,
            onSkipClick = onSkipClick,
            onLottieProgressUpdate = onLottieProgressUpdate,
        )
    }
}

/**
 * 引导页内容视图
 *
 * 组合两层内容：底层是引导分页，上层是 Lottie 开场动画。动画阶段推进时两层交叉过渡。
 *
 * @param guidePages 引导页数据列表
 * @param currentPageIndex 当前页面索引
 * @param isLastPage 是否为最后一页
 * @param pagerState 分页器状态
 * @param animationPhase 开场动画阶段
 * @param lottieFrame Lottie 当前帧号
 * @param isAnimationCompleted 开场动画核心阶段是否结束
 * @param onNextClick 下一页按钮点击回调
 * @param onSkipClick 跳过按钮点击回调
 * @param onLottieProgressUpdate Lottie 进度更新回调
 * @author Joker.X
 */
@Composable
private fun GuideContentView(
    guidePages: List<GuidePageData>,
    currentPageIndex: Int,
    isLastPage: Boolean,
    pagerState: PagerState,
    animationPhase: GuideAnimationPhase,
    lottieFrame: Int,
    isAnimationCompleted: Boolean,
    onNextClick: (PagerState) -> Unit,
    onSkipClick: () -> Unit,
    onLottieProgressUpdate: (Int, Int) -> Unit,
) {
    // 开场动画资源是否不可用：解析失败时跳过动画直接展示引导内容，避免停留在空白页
    var isAnimationUnavailable by remember { mutableStateOf(false) }

    // 引导内容透明度：交叉淡入区间由 0 递增到 1，之后保持完全可见
    val contentAlpha by animateFloatAsState(
        targetValue = when {
            isAnimationUnavailable -> 1f
            lottieFrame < CROSS_FADE_START_FRAME -> 0f
            lottieFrame < CROSS_FADE_END_FRAME ->
                ((lottieFrame - CROSS_FADE_START_FRAME) / (CROSS_FADE_END_FRAME - CROSS_FADE_START_FRAME).toFloat())
                    .coerceIn(0f, 1f)
            else -> 1f
        },
        animationSpec = tween(durationMillis = 16),
        label = "guide_content_alpha",
    )

    // 动画层透明度：整个开场序列保持可见，阶段结束后由外部移除
    val lottieAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 16),
        label = "guide_lottie_alpha",
    )

    // 动画层垂直位移：交叉区间内按缓动曲线上移到顶部，之后停在顶部
    val lottieOffsetY = when {
        lottieFrame < CROSS_FADE_START_FRAME -> 0.dp
        lottieFrame < CROSS_FADE_END_FRAME -> {
            val progress = ((lottieFrame - CROSS_FADE_START_FRAME) /
                (CROSS_FADE_END_FRAME - CROSS_FADE_START_FRAME).toFloat()).coerceIn(0f, 1f)
            val easedProgress = FastOutSlowInEasing.transform(progress)
            (GuideLottieOffsetDistance * easedProgress).dp
        }
        else -> GuideLottieOffsetDistance.dp
    }

    FullScreenBox {
        // 引导分页层
        GuidePagerContent(
            guidePages = guidePages,
            currentPageIndex = currentPageIndex,
            isLastPage = isLastPage,
            pagerState = pagerState,
            isAnimationCompleted = isAnimationCompleted || isAnimationUnavailable,
            onNextClick = onNextClick,
            onSkipClick = onSkipClick,
            modifier = Modifier.alpha(contentAlpha),
        )

        // 开场动画层，动画结束或资源不可用时不再参与组合
        if (animationPhase != GuideAnimationPhase.Completed && !isAnimationUnavailable) {
            WelcomeLottieOverlay(
                alpha = lottieAlpha,
                offsetY = lottieOffsetY,
                onProgressUpdate = onLottieProgressUpdate,
                onUnavailable = { isAnimationUnavailable = true },
            )
        }
    }
}

/**
 * 引导页分页内容
 *
 * @param guidePages 引导页数据列表
 * @param currentPageIndex 当前页面索引
 * @param isLastPage 是否为最后一页
 * @param pagerState 分页器状态
 * @param isAnimationCompleted 开场动画核心阶段是否结束
 * @param onNextClick 下一页按钮点击回调
 * @param onSkipClick 跳过按钮点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun GuidePagerContent(
    guidePages: List<GuidePageData>,
    currentPageIndex: Int,
    isLastPage: Boolean,
    pagerState: PagerState,
    isAnimationCompleted: Boolean,
    onNextClick: (PagerState) -> Unit,
    onSkipClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 跳过按钮透明度：开场动画上移结束后才可操作
    val skipButtonAlpha by animateFloatAsState(
        targetValue = if (isAnimationCompleted) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "guide_skip_button_alpha",
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 顶部跳过按钮
        SpaceBetweenRow(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.width(1.dp))
            // 文本按钮使用自定义配色，AppTextButton 未暴露对应颜色参数，保留 COUI TextButton。
            TextButton(
                text = stringResource(R.string.guide_skip),
                onClick = onSkipClick,
                // 跳过是弱操作：使用透明底与次要文字色，避免与主按钮争夺视觉焦点
                colors = ButtonDefaults.textButtonColors(
                    color = Color.Transparent,
                    disabledColor = Color.Transparent,
                    textColor = AppColors.onSurfaceContainerVariant,
                ),
                modifier = Modifier
                    .padding(SpacePaddingLarge)
                    .alpha(skipButtonAlpha),
            )
        }

        // 主要内容区域：分页、指示器与按钮自上而下排列
        FullScreenColumn(
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SpaceVerticalXXLarge()
            SpaceVerticalLarge()

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                if (page < guidePages.size) {
                    GuidePageContent(
                        pageData = guidePages[page],
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            SpaceVerticalXXLarge()

            // 页面指示器
            PageIndicator(
                pageCount = guidePages.size,
                currentPage = currentPageIndex,
                modifier = Modifier.padding(vertical = SpacePaddingLarge),
            )

            // 末页按钮加宽，文案切换为「开始体验」
            val buttonText = if (isLastPage) {
                stringResource(R.string.guide_start_experience)
            } else {
                stringResource(R.string.guide_continue)
            }
            val animatedButtonWidth by animateDpAsState(
                targetValue = if (isLastPage) 160.dp else 120.dp,
                animationSpec = tween(300),
                label = "guide_button_width",
            )

            AppButton(text = buttonText,
                onClick = { onNextClick(pagerState) },
                modifier = Modifier.width(animatedButtonWidth)
            )

            SpaceVerticalXXLarge()

            // 底部安全区占位，避免按钮被导航栏遮挡
            Box(modifier = Modifier.height(bottomSafeArea()))
        }
    }
}

/**
 * Lottie 开场动画覆盖层
 *
 * 按动画自身时长匀速推进整场序列，并在交叉区间把播放进度暂停在指定帧，实现「上移让位」的效果。
 *
 * @param alpha 动画层透明度
 * @param offsetY 动画层垂直偏移
 * @param onProgressUpdate 开场序列进度更新回调
 * @param onUnavailable 动画资源解析失败回调，由外层回退到无动画形态
 * @author Joker.X
 */
@Composable
private fun WelcomeLottieOverlay(
    alpha: Float,
    offsetY: Dp,
    onProgressUpdate: (Int, Int) -> Unit,
    onUnavailable: () -> Unit,
) {
    val compositionResult = rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.welcome))
    val composition by compositionResult

    LaunchedEffect(compositionResult.isFailure) {
        // 资源不可用时立即通知外层展示引导内容，避免长时间空白
        if (compositionResult.isFailure) onUnavailable()
    }

    // 整场开场序列进度，取值 0 到 1，包含播放、暂停上移与恢复播放
    val sequenceProgress = remember { Animatable(initialValue = 0f) }

    LaunchedEffect(composition) {
        // 动画资源就绪后按原始帧率匀速播放，保证时长与设计稿一致
        val loadedComposition = composition ?: return@LaunchedEffect
        val frameRate = loadedComposition.frameRate
        val totalFrames = loadedComposition.endFrame - loadedComposition.startFrame
        if (frameRate <= 0f || totalFrames <= 0f) return@LaunchedEffect
        val duration = (totalFrames * 1000 / frameRate).toInt()
        sequenceProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = duration, easing = LinearEasing),
        )
    }

    LaunchedEffect(sequenceProgress.value, composition) {
        // 每帧上报帧号，由 ViewModel 换算动画阶段
        loadedCompositionOf(composition, sequenceProgress.value)?.let { (frame, totalFrames) ->
            onProgressUpdate(frame, totalFrames)
        }
    }

    // 交叉区间内 Lottie 停在起始帧，其余区间正常播放
    val totalFrames = composition?.let { (it.endFrame - it.startFrame).toInt() } ?: 1
    val pausedProgress = CROSS_FADE_START_FRAME.toFloat() / totalFrames
    val resumeProgress = CROSS_FADE_END_FRAME.toFloat() / totalFrames
    val lottieProgress = when {
        sequenceProgress.value < pausedProgress -> sequenceProgress.value
        sequenceProgress.value < resumeProgress -> pausedProgress
        else -> sequenceProgress.value
    }

    CenterBox(
        modifier = Modifier
            .fillMaxSize()
            .alpha(alpha),
    ) {
        LottieAnimation(
            composition = composition,
            progress = { lottieProgress },
            modifier = Modifier
                .size(GuideLottieSize)
                .offset(y = offsetY),
        )
    }
}

/**
 * 把序列进度换算为当前帧号
 *
 * @param composition 已加载的 Lottie 组合，为空表示资源尚未就绪
 * @param progress 序列进度，取值 0 到 1
 * @return 当前帧号与总帧数，资源未就绪时返回 null
 * @author Joker.X
 */
private fun loadedCompositionOf(
    composition: com.airbnb.lottie.LottieComposition?,
    progress: Float,
): Pair<Int, Int>? {
    val loaded = composition ?: return null
    val totalFrames = (loaded.endFrame - loaded.startFrame).toInt()
    if (totalFrames <= 0) return null
    return (progress * totalFrames).toInt() to totalFrames
}

/**
 * 引导页单页内容
 *
 * @param pageData 页面数据
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun GuidePageContent(
    pageData: GuidePageData,
    modifier: Modifier = Modifier,
) {
    CenterColumn(modifier = modifier) {
        Image(
            painter = painterResource(id = pageData.image),
            contentDescription = pageData.title,
            modifier = Modifier.size(GuideImageSize),
        )

        SpaceVerticalXXLarge()

        AppText(
            text = pageData.title,
            style = AppTextStyles.title1,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = SpaceHorizontalXXLarge),
        )

        SpaceVerticalXLarge()

        AppText(
            text = pageData.description,
            style = AppTextStyles.body2.copy(lineHeight = 24.sp),
            color = AppColors.onSurfaceContainerVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = SpaceHorizontalXXLarge),
        )
    }
}

/**
 * 页面指示器
 *
 * @param pageCount 总页数
 * @param currentPage 当前页面索引
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun PageIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
) {
    CenterRow(
        modifier = modifier.fillMaxWidth(),
        fillMaxWidth = false,
    ) {
        repeat(pageCount) { index ->
            val isSelected = index == currentPage
            // 选中态拉长为短横条并提高不透明度
            val animatedWidth by animateDpAsState(
                targetValue = if (isSelected) IndicatorSelectedWidth else IndicatorDotWidth,
                animationSpec = tween(300),
                label = "guide_indicator_width",
            )
            val animatedAlpha by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0.4f,
                animationSpec = tween(300),
                label = "guide_indicator_alpha",
            )

            Box(
                modifier = Modifier
                    .width(animatedWidth)
                    .height(IndicatorDotWidth)
                    // 指示点与选中短横条都是整圆胶囊，交给平滑圆角按短边自动取软胶囊权重。
                    .squircleBackground(
                        color = COUITheme.colorScheme.primary.copy(alpha = animatedAlpha),
                        cornerRadius = IndicatorDotWidth / 2,
                        weight = COUIRoundCorner.UnspecifiedWeight,
                    ),
            )

            if (index < pageCount - 1) {
                Box(
                    modifier = Modifier
                        .width(IndicatorDotWidth)
                        .height(1.dp),
                )
            }
        }
    }
}

/**
 * 引导页首屏预览
 *
 * @param preview 预览输入数据
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun GuideScreenPreview(
    @PreviewParameter(GuidePreviewDataProvider::class) preview: GuidePreviewData,
) {
    AppTheme {
        GuideScreenView(preview)
    }
}

/**
 * 引导页末页深色预览
 *
 * @param preview 预览输入数据
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun GuideScreenPreviewDark(
    @PreviewParameter(GuidePreviewDataProvider::class) preview: GuidePreviewData,
) {
    AppTheme(darkTheme = true) {
        GuideScreenView(preview)
    }
}

/**
 * 由预览输入渲染引导页
 *
 * @param preview 预览输入数据
 * @author Joker.X
 */
@Composable
private fun GuideScreenView(preview: GuidePreviewData) {
    GuideScreen(
        guidePages = preview.guidePages,
        currentPageIndex = preview.currentPageIndex,
        isLastPage = preview.isLastPage,
        animationPhase = preview.animationPhase,
        lottieFrame = preview.lottieFrame,
        isAnimationCompleted = preview.isAnimationCompleted,
    )
}

/**
 * 交叉淡入起始帧号
 */
private const val CROSS_FADE_START_FRAME = 200

/**
 * 交叉淡入结束帧号，也是跳过按钮出现与动画层开始退场的帧号
 */
private const val CROSS_FADE_END_FRAME = 300
