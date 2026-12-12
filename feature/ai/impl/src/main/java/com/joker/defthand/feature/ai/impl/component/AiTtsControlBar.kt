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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.tts.AiTtsState
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 朗读播放条。
 *
 * 朗读期间常驻在消息列表上方，提供播放/暂停、上一句、下一句、定位与退出。
 * 布局按「主操作在左、辅助操作在右」排列，退出放在最右端避免误触。
 *
 * @param state 朗读状态
 * @param onPlayPause 播放或暂停
 * @param onPrevious 上一句
 * @param onNext 下一句
 * @param onLocate 定位到正在朗读的消息
 * @param onClose 退出朗读
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
fun AiTtsControlBar(
    state: AiTtsState,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onLocate: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing = state == AiTtsState.PLAYING
    Row(
        modifier = modifier
            // 胶囊按内容撑开，不做整宽铺满，悬浮在消息流之上更像一个浮层控件。
            .shadow(elevation = CAPSULE_ELEVATION, shape = ShapeCircle)
            .clip(ShapeCircle)
            .background(AppColors.surface)
            .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        // 播放/暂停：主操作，实心主色圆形。
        Box(
            modifier = Modifier
                .size(CONTROL_SIZE)
                .clip(CircleShape)
                .background(AppColors.primary)
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = playing,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "ttsPlayPause",
            ) { isPlaying ->
                CommonIcon(
                    painter = painterResource(
                        if (isPlaying) CoreRes.drawable.ic_tabler_player_pause else CoreRes.drawable.ic_tabler_player_play,
                    ),
                    contentDescription = stringResource(
                        if (isPlaying) AiRes.string.ai_tts_pause else AiRes.string.ai_tts_resume,
                    ),
                    size = SizeIconAction,
                    tint = AppColors.onPrimary,
                )
            }
        }
        // 上一句 / 下一句：与播放按钮同一套媒体图标，语义比箭头更准确。
        TtsRoundIcon(
            iconRes = AiRes.drawable.ic_tabler_player_skip_back,
            description = stringResource(AiRes.string.ai_tts_previous),
            onClick = onPrevious,
        )
        TtsRoundIcon(
            iconRes = AiRes.drawable.ic_tabler_player_skip_forward,
            description = stringResource(AiRes.string.ai_tts_next),
            onClick = onNext,
        )
        // 定位：把列表滚到正在朗读的消息。
        TtsRoundIcon(
            iconRes = CoreRes.drawable.ic_tabler_focus_centered,
            description = stringResource(AiRes.string.ai_tts_locate),
            onClick = onLocate,
        )
        // 关闭放在最右端，与主操作保持间距，避免误触。
        HS()
        TtsRoundIcon(
            iconRes = CoreRes.drawable.ic_tabler_x,
            description = stringResource(AiRes.string.ai_tts_close),
            onClick = onClose,
        )
    }
}

/**
 * 圆形图标按钮。
 *
 * @param iconRes 图标
 * @param description 无障碍描述
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun TtsRoundIcon(iconRes: Int, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(CONTROL_SIZE)
            .clip(ShapeCircle)
            .background(AppColors.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            painter = painterResource(iconRes),
            contentDescription = description,
            size = SizeIconAction,
            tint = AppColors.onSurfaceVariantSummary,
        )
    }
}

/** 控制按钮尺寸。 */
private val CONTROL_SIZE = 32.dp

/** 胶囊投影高度。 */
private val CAPSULE_ELEVATION = 6.dp

/**
 * 朗读控制条浅色/深色预览。
 *
 * 播放中展示暂停入口，与空闲态共用同一套按钮布局。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiTtsControlBarPreview() {
    AppTheme {
        AiTtsControlBar(
            state = AiTtsState.PLAYING,
            onPlayPause = {},
            onPrevious = {},
            onNext = {},
            onLocate = {},
            onClose = {},
        )
    }
}

/**
 * 朗读控制条空闲态浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiTtsControlBarIdlePreview() {
    AppTheme {
        AiTtsControlBar(
            state = AiTtsState.IDLE,
            onPlayPause = {},
            onPrevious = {},
            onNext = {},
            onLocate = {},
            onClose = {},
        )
    }
}
