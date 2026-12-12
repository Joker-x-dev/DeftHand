package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.isInDarkTheme
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.squircle.squircleBorder
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import io.github.suqi8.coui.kmp.theme.COUIRoundCorner

/**
 * 输入胶囊的实底卡片容器。
 *
 * 只负责外壳：圆角与左右留白的形态动画、不透明容器底色与内边距。
 * 容器底色取 [AppColors.surfaceContainer] 实色填充，不叠材质层、不做半透明，
 * 背后内容不会透出，输入文本在任何滚动内容上都保持可读；
 * 深色下补一层极细描边，避免实底卡片与深色背景融在一起。
 * 圆角与左右留白读取输入区统一的形态切换规格，与工具行高度、按钮位移同步过渡。
 *
 * @param expanded 是否展开：展开为圆角矩形，收起与录音为胶囊
 * @param modifier 修饰符
 * @param contentPadding 卡片内边距
 * @param content 卡片内容
 * @author Joker.X
 */
@Composable
internal fun ComposerCardSurface(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    // 展开态圆角矩形（22dp），收起与录音态胶囊（27dp），圆角随形态平滑过渡。
    val radius by animateDpAsState(
        targetValue = if (expanded) 22.dp else 27.dp,
        animationSpec = ComposerMorphDpSpec,
        label = "composerCardRadius",
    )
    // 收起态左右留白 28dp（更窄的胶囊），展开态取设计系统中等水平间距。
    val horizontalMargin by animateDpAsState(
        targetValue = if (expanded) SpaceHorizontalMedium else 28.dp,
        animationSpec = ComposerMorphDpSpec,
        label = "composerCardMargin",
    )
    Box(
        modifier = modifier
            .padding(horizontal = horizontalMargin)
            .fillMaxWidth()
            // 平滑圆角实底填充：圆角在矩形与胶囊之间过渡，全圆形态按软胶囊权重绘制。
            .squircleSurface(
                color = AppColors.surfaceContainer,
                cornerRadius = radius,
                weight = COUIRoundCorner.UnspecifiedWeight,
            )
            .then(
                if (isInDarkTheme()) {
                    Modifier.squircleBorder(
                        width = 0.5.dp,
                        color = AppColors.outline.copy(alpha = 0.3f),
                        cornerRadius = radius,
                        weight = COUIRoundCorner.UnspecifiedWeight,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        Box(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

/**
 * 卡片容器浅色与深色预览。
 *
 * 同时覆盖收起态胶囊与展开态圆角矩形，核对两种圆角的平滑度。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ComposerCardSurfacePreview() {
    AppTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(vertical = SpaceHorizontalLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceHorizontalLarge),
        ) {
            ComposerCardSurface(expanded = false, contentPadding = PaddingValues(7.dp)) {
                ComposerCardSurfacePreviewText("卡片容器")
            }
            ComposerCardSurface(expanded = true, contentPadding = PaddingValues(7.dp)) {
                ComposerCardSurfacePreviewText("展开卡片容器")
            }
        }
    }
}

/**
 * 预览用卡片内容。
 *
 * @param text 文案
 * @author Joker.X
 */
@Composable
private fun ComposerCardSurfacePreviewText(text: String) {
    AppText(
        text = text,
        level = AppTextLevel.BODY,
        color = AppColors.onSurface,
        modifier = Modifier.padding(horizontal = SpaceHorizontalLarge),
    )
}
