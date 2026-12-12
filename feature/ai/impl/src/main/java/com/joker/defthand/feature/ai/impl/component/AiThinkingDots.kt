package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.valentinilk.shimmer.ShimmerBounds
import com.valentinilk.shimmer.rememberShimmer
import com.valentinilk.shimmer.shimmer
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 思考中的行内提示。
 *
 * 左侧是 AI 标识，右侧是带微光扫过的提示文案，用来表达「模型正在处理」。
 * 与助手正文同字号同基线，从提示切到首字时行高不变，视觉上连续。
 *
 * @param text 提示文案
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AiThinkingIndicator(text: String, modifier: Modifier = Modifier) {
    // 微光复用项目的骨架屏依赖，扫光范围跟随可见区域，长列表里也能持续扫过。
    val shimmer = rememberShimmer(shimmerBounds = ShimmerBounds.View)
    Row(
        modifier = modifier.shimmer(shimmer),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        CommonIcon(
            painter = painterResource(CoreRes.drawable.ic_tabler_sparkles),
            contentDescription = null,
            size = SizeIconAction,
            tint = AppColors.onSurfaceVariantSummary,
        )
        AppText(
            text = text,
            level = AppTextLevel.BODY,
            color = AppColors.onSurfaceVariantSummary,
        )
    }
}

/**
 * 思考指示器浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiThinkingIndicatorPreview() {
    AppTheme {
        AiThinkingIndicator(text = PreviewThinkingText)
    }
}

/** 思考指示器预览文案。 */
private const val PreviewThinkingText = "正在查看当前页面"
