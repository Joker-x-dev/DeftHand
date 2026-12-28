package com.joker.defthand.core.ui.component.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.Card

/** 最近一层卡片的实际圆角，供列表项转场与外侧轮廓对齐。 */
internal val LocalAppCardRadius = compositionLocalOf { RadiusExtraLarge }

/**
 * 应用统一卡片。
 *
 * 卡片底色、平滑圆角填充与按压着色全部由 COUI [Card] 绘制，封装层不叠加底色、阴影或裁剪。
 * 需要点击反馈时传入 [onClick]，由 COUI 的按压着色负责反馈；不传时保持静态卡片。
 *
 * @param modifier 修饰符
 * @param containerTransform 正文单击进入应用内页面时，从当前容器展开
 * @param onClick 卡片点击回调，为空时卡片不可点击
 * @param cornerRadius 卡片圆角，默认 [RadiusExtraLarge]（24dp，与 COUI 卡片默认圆角一致）
 * @param insideMargin 卡片内容内边距，默认 0dp 与 COUI Card 保持一致，内容贴边由调用方按需传入
 * @param content 卡片内容
 * @author Joker.X
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = RadiusExtraLarge,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    containerTransform: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val navigation = if (containerTransform && onClick != null) {
        rememberContainerNavigation(onClick, cornerRadius)
    } else null
    CompositionLocalProvider(LocalAppCardRadius provides cornerRadius) {
        if (onClick == null) {
            Card(
                modifier = modifier,
                cornerRadius = cornerRadius,
                insideMargin = insideMargin,
                content = content,
            )
        } else {
            Card(
                modifier = modifier.then(navigation?.modifier ?: Modifier),
                cornerRadius = cornerRadius,
                insideMargin = insideMargin,
                onClick = navigation?.onClick ?: onClick,
                content = content,
            )
        }
    }
}

/**
 * 卡片浅色 + 深色预览
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppCardPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppText(text = "服务运行状态", level = AppTextLevel.SUBTITLE)
                Spacer(modifier = Modifier.height(SpaceVerticalSmall))
                AppText(
                    text = "录制与规则共用同一个执行引擎",
                    level = AppTextLevel.CAPTION,
                )
            }
            AppCard(modifier = Modifier.fillMaxWidth(), onClick = {}) {
                AppText(text = "可点击卡片")
            }
        }
    }
}
