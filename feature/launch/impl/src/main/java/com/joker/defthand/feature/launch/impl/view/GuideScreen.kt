package com.joker.defthand.feature.launch.impl.view

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppBox
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.FullScreenColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SizeGuideActionHeight
import com.joker.defthand.core.designsystem.theme.SizeGuideArt
import com.joker.defthand.core.designsystem.theme.SizeGuideBlur
import com.joker.defthand.core.designsystem.theme.SizeGuideContentMaxWidth
import com.joker.defthand.core.designsystem.theme.SizeGuideGreeting
import com.joker.defthand.core.designsystem.theme.SizeGuideLogo
import com.joker.defthand.core.designsystem.theme.SizeTopBarControl
import com.joker.defthand.core.designsystem.theme.SpaceGuideGreeting
import com.joker.defthand.core.designsystem.theme.SpaceGuideHeading
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXXLarge
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.indicator.AppPageIndicator
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.launch.impl.R
import com.joker.defthand.feature.launch.impl.model.GuidePageData
import com.joker.defthand.feature.launch.impl.viewmodel.GuideViewModel
import kotlin.math.abs
import kotlin.math.pow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 记录引导展示状态并绑定退出事件。
 * @param viewModel 引导状态持有者
 */
@Composable
internal fun GuideRoute(viewModel: GuideViewModel = hiltViewModel()) {
    LaunchedEffect(viewModel) { viewModel.markGuideShown() }
    GuideScreen(onFinish = { navigateBack() })
}

/**
 * 统一管理翻页手势、按钮与指示器的页码。
 * @param initialPage 首次显示的引导页
 * @param onFinish 关闭或完成引导
 */
@Composable
private fun GuideScreen(initialPage: Int = 0, onFinish: () -> Unit) {
    val pager = rememberPagerState(initialPage = initialPage) { GuidePageData.entries.size }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val goTo: (Int) -> Unit = { page ->
        if (!pager.isScrollInProgress && page in GuidePageData.entries.indices) {
            scope.launch {
                pager.animateScrollToPage(page, animationSpec = spring(dampingRatio = 0.92f, stiffness = 210f))
            }
        }
    }
    LaunchedEffect(pager) {
        // 仅在实际换页后触发，取消拖动和恢复页码不会产生额外振动。
        snapshotFlow { pager.settledPage }.drop(1).collect {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    AppScaffold(topBar = null, showBackIcon = false, backgroundColor = AppColors.surface) {
        GuideContent(pager, goTo, onFinish)
    }
}

/**
 * 固定顶部操作和底部继续按钮，图文区域独立响应滑动。
 * @param pager 分页状态
 * @param goTo 切换到指定页
 * @param onFinish 结束引导
 */
@Composable
private fun GuideContent(pager: PagerState, goTo: (Int) -> Unit, onFinish: () -> Unit) {
    val page = pager.settledPage
    val last = page == pager.pageCount - 1
    val haptic = LocalHapticFeedback.current
    FullScreenColumn(horizontalAlignment = Alignment.CenterHorizontally) {
        AppBox(
            modifier = Modifier.widthIn(max = SizeGuideContentMaxWidth)
                .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
            contentAlignment = Alignment.CenterEnd,
        ) {
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_x),
                contentDescription = stringResource(R.string.guide_close),
                onClick = onFinish,
            )
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            beyondViewportPageCount = 1,
        ) { index ->
            GuidePage(GuidePageData.entries[index], pager, index)
        }
        // 首屏保留指示器占位，翻页时底部操作不会上下跳动。
        AppBox(
            modifier = Modifier.height(SizeTopBarControl),
            contentAlignment = Alignment.Center,
        ) {
            if (pager.currentPage != 0 || pager.currentPageOffsetFraction > 0f) {
                AppPageIndicator(
                    state = pager,
                    onDotClick = goTo,
                    modifier = Modifier.graphicsLayer {
                        val t = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        alpha = t
                        val radius = SpaceVerticalSmall.toPx() * (1f - t)
                        renderEffect = if (radius > 0.5f) BlurEffect(radius, radius) else null
                    },
                )
            }
        }
        GuideAction(last) {
            if (!pager.isScrollInProgress) {
                if (last) {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onFinish()
                } else {
                    goTo(page + 1)
                }
            }
        }
    }
}

/**
 * 保持胶囊及其按压反馈连续，末页只切换内部文案。
 * @param last 是否到达末页
 * @param onClick 继续或完成事件
 */
@Composable
private fun GuideAction(last: Boolean, onClick: () -> Unit) {
    AppButton(
        onClick = onClick,
        modifier = Modifier.padding(horizontal = SpaceHorizontalXLarge).padding(bottom = SpaceVerticalLarge),
        minWidth = SizeGuideActionHeight,
        minHeight = SizeGuideActionHeight,
        insideMargin = PaddingValues(horizontal = SpaceHorizontalXLarge, vertical = SpaceVerticalSmall),
    ) {
        AnimatedContent(
            targetState = last,
            contentAlignment = Alignment.Center,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            label = "guideAction",
        ) { done ->
            val clarity = transition.animateFloat(label = "guideActionClarity") {
                if (it == EnterExitState.Visible) 1f else 0f
            }
            AppText(
                text = stringResource(if (done) R.string.guide_start_experience else R.string.guide_continue),
                style = AppTextStyles.body1,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    val radius = SpaceVerticalSmall.toPx() * (1f - clarity.value).coerceIn(0f, 1f)
                    renderEffect = if (radius > 0.5f) BlurEffect(radius, radius) else null
                },
            )
        }
    }
}

/**
 * 按滑动距离控制前后景视差，欢迎标志可点按重播。
 * @param data 当前页图文
 * @param pager 共享的手势进度
 * @param index 当前图文所在的位置
 */
@Composable
private fun GuidePage(data: GuidePageData, pager: PagerState, index: Int) {
    val welcome = data == GuidePageData.Welcome
    val active = pager.settledPage == index && pager.targetPage == index
    val preview = LocalInspectionMode.current
    val accent = AppColors.primary
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val entry = remember { Animatable(if (preview) 1f else 0f) }
    val entrance = remember(entry) { GuideEntrance(entry) }
    LaunchedEffect(Unit) {
        if (preview) return@LaunchedEffect
        entry.snapTo(0f)
        val duration = if (welcome) GuideEntrance.DURATION else 1300
        // 等待引导页滑入主要可视区域，避免标志显现时被屏幕边缘裁掉。
        val delayMillis = if (welcome) 220 else 0
        entry.animateTo(1f, tween(duration, delayMillis = delayMillis, easing = LinearEasing))
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer {
            // 后页从侧面进入，前页缩小并以较慢速度退至背景。
            val distance = index - pager.currentPage - pager.currentPageOffsetFraction
            val behind = (-distance).coerceIn(0f, 1f)
            translationX = direction * size.width * behind * 0.72f
            scaleX = 1f - behind * 0.06f
            scaleY = scaleX
            alpha = (1f - abs(distance)).coerceIn(0f, 1f)
        },
        contentAlignment = Alignment.Center,
    ) {
        val artSize = minOf(maxWidth * 0.68f, maxHeight * 0.48f, SizeGuideArt)
        val logoSize = minOf(SizeGuideLogo, maxHeight * 0.4f)
        AppColumn(
            modifier = Modifier.widthIn(max = SizeGuideContentMaxWidth).verticalScroll(rememberScrollState())
                .padding(horizontal = SpaceHorizontalXLarge, vertical = SpaceVerticalSmall),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (welcome) {
                Image(
                    painter = painterResource(data.image),
                    contentDescription = null,
                    modifier = Modifier.size(logoSize).then(entrance.logo()),
                )
                GuideGreeting(
                    Modifier.padding(top = SpaceGuideGreeting).fillMaxWidth().height(SizeGuideGreeting),
                    active,
                )
            } else {
                Image(
                    painter = painterResource(data.image),
                    contentDescription = null,
                    modifier = Modifier.size(artSize).graphicsLayer {
                        val distance = (index - pager.currentPage - pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                        val pop = ((entry.value * 1300f - 220f) / 510f).coerceIn(0f, 1f)
                        val t = 1f - pop
                        val scale = 1f + t * t * (0.85f - 1.15f * t) - 0.12f * abs(distance)
                        scaleX = scale
                        scaleY = scale
                        rotationZ = distance * 6f
                        alpha = (pop * 3f).coerceAtMost(1f)
                        val blur = SizeGuideBlur.toPx() * maxOf(abs(distance), t)
                        renderEffect = if (blur > 0.5f) BlurEffect(blur, blur) else null
                    }.drawBehind {
                        drawCircle(
                            Brush.radialGradient(listOf(accent.copy(alpha = 0.15f), accent.copy(alpha = 0f))),
                        )
                    },
                )
            }
            AppText(
                text = stringResource(data.title),
                style = AppTextStyles.title2,
                color = AppColors.onSurface,
                textAlign = TextAlign.Center,
                modifier = if (welcome) {
                    Modifier.padding(top = SpaceGuideHeading).then(entrance.title(accent))
                } else {
                    Modifier.padding(top = SpaceVerticalXXLarge).rise(entry, 2, pager, index)
                },
            )
            AppText(
                text = stringResource(data.description),
                color = AppColors.onSurfaceSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = SpaceVerticalSmall).then(
                    if (welcome) entrance.description() else Modifier.rise(entry, 3, pager, index),
                ),
            )
        }
    }
}

/**
 * 根据首次入场和分页距离错开标题、正文的上浮时间。
 * @param entry 入场时间轴
 * @param order 元素入场顺序
 * @param pager 当前分页进度
 * @param index 图文页码
 * @return 仅在图层阶段读取进度的修饰符
 */
private fun Modifier.rise(
    entry: Animatable<Float, *>,
    order: Int,
    pager: PagerState,
    index: Int,
): Modifier = graphicsLayer {
    val distance = abs(index - pager.currentPage - pager.currentPageOffsetFraction)
    val time = ((entry.value * 1300f - order * 70f) / 480f).coerceIn(0f, 1f)
    val progress = (1f - (1f - time).pow(3)) * (1f - distance * (1f + order * 0.12f)).coerceIn(0f, 1f)
    alpha = progress
    translationY = SpaceVerticalXLarge.toPx() * (1f - progress)
    val radius = SizeGuideBlur.toPx() * (1f - progress)
    renderEffect = if (radius > 0.5f) BlurEffect(radius, radius) else null
}

/** 欢迎页明暗预览。 */
@ScreenPreview
@ScreenPreviewDark
@Composable
private fun WelcomePreview() {
    AppTheme { GuideScreen {} }
}

/** 功能介绍页明暗预览。 */
@ScreenPreview
@ScreenPreviewDark
@Composable
private fun GuidePreview() {
    AppTheme { GuideScreen(initialPage = 1) {} }
}
