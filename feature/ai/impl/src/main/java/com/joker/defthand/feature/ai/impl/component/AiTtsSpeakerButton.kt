package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 消息朗读按钮。
 *
 * 未朗读时是中性色的喇叭图标；朗读中变成主色高亮圆形，再点一次停止。
 * 两种状态用内容切换动画过渡，避免图标硬切。
 *
 * @param speaking 该消息是否正在朗读
 * @param onClick 点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AiTtsSpeakerButton(
    speaking: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(ShapeSmall)
            .clickable(onClick = onClick)
            .padding(SpacePaddingXSmall),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = speaking,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "ttsSpeaker",
        ) { active ->
            if (active) {
                Box(
                    modifier = Modifier
                        .size(SPEAKER_SIZE)
                        .clip(CircleShape)
                        .background(AppColors.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CommonIcon(
                        painter = painterResource(AiRes.drawable.ic_tabler_volume),
                        contentDescription = stringResource(AiRes.string.ai_tts_stop),
                        size = SizeIconAction,
                        tint = AppColors.primary,
                    )
                }
            } else {
                CommonIcon(
                    painter = painterResource(AiRes.drawable.ic_tabler_volume),
                    contentDescription = stringResource(AiRes.string.ai_tts_read),
                    size = SizeIconAction,
                    tint = AppColors.onSurfaceVariantSummary,
                )
            }
        }
    }
}

/** 喇叭图标尺寸。 */
private val SPEAKER_SIZE = 28.dp

/**
 * 朗读按钮浅色/深色预览。
 *
 * 同时展示未朗读与朗读中两种图标状态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiTtsSpeakerButtonPreview() {
    AppTheme {
        Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
            AiTtsSpeakerButton(speaking = false, onClick = {})
            AiTtsSpeakerButton(speaking = true, onClick = {})
        }
    }
}
