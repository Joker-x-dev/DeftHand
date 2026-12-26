package com.joker.defthand.feature.auth.api.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.CenterBox
import com.joker.defthand.core.designsystem.component.TopColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXXLarge
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel

/**
 * 带动画效果的二级认证页面骨架
 *
 * 由 AppScaffold 统一承载小标题与返回按钮，内容自下方滑入。认证与账号表单页属于输入型页面，
 * 顶部栏只保留小标题形态，页面滚动不再联动大标题折叠，表单因此始终获得完整的顶部内边距。
 *
 * @param title 页面标题
 * @param modifier 外部修饰符
 * @param onBackClick 返回按钮点击回调
 * @param content 页面内容
 * @author Joker.X
 */
@Composable
fun AnimatedAuthPage(
    title: String,
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    // 预览环境直接展示内容，避免动画未播放导致预览空白
    val inPreview = LocalInspectionMode.current
    // 记录动画是否已播放，避免配置变更后重复入场
    val isAnimationPlayed = rememberSaveable { mutableStateOf(false) }
    val animationState = remember {
        MutableTransitionState(isAnimationPlayed.value || inPreview)
    }

    LaunchedEffect(Unit) {
        animationState.targetState = true
        isAnimationPlayed.value = true
    }

    AppScaffold(
        backgroundColor = AppColors.background,
        topBarColor = AppColors.background,
        titleText = title,
        onBackClick = onBackClick,
        // 表单型页面用 COUI 小标题形态：标题与返回按钮常驻，表单不被大标题折叠挤压。
        useLargeTopBar = false,
    ) { _ ->
        AnimatedVisibility(
            visibleState = animationState,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 400),
            ),
        ) {
            CenterBox(modifier = Modifier.fillMaxSize()) {
                TopColumn(
                    modifier = modifier
                        .widthIn(max = 480.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = SpaceHorizontalXXLarge)
                        // 顶部呼吸间距：标题由骨架的顶部栏承载，内容从标题下方安全区之后开始。
                        .padding(top = SpaceVerticalXXLarge),
                ) {
                    content()

                    // 底部安全区占位
                    Spacer(modifier = Modifier.height(bottomSafeArea()))
                }
            }
        }
    }
}

/**
 * 认证页面骨架浅色 + 深色预览。
 *
 * 表单占位用于核对小标题、返回按钮与内容顶部间距。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AnimatedAuthPagePreview() {
    AppTheme {
        AnimatedAuthPage(title = "登录", onBackClick = {}) {
            AppText(text = "认证表单内容", level = AppTextLevel.SECONDARY)
        }
    }
}
