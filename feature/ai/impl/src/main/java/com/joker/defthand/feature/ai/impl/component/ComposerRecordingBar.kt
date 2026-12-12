package com.joker.defthand.feature.ai.impl.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.squircle.squircleSurface
import kotlin.math.PI
import kotlin.math.sin

/**
 * 输入胶囊录音形态的中部内容：识别中的实时文本与语音波形。
 *
 * 取消录音与停止录音由输入行两端的槽位承载（见 composerSlotState），
 * 本组件只负责录音行中部，波形与两端按钮同高，录音行的取消 / 停止与波形垂直居中。
 *
 * @param partialText 识别中的实时文本
 * @author Joker.X
 */
@Composable
internal fun ComposerRecordingBar(partialText: String = "") {
    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
        if (partialText.isNotBlank()) {
            // 识别中的实时文本，让用户在结束后发送前先确认内容。
            AppText(
                text = partialText,
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = SpaceHorizontalSmall),
            )
        }
        // 波形容器与按钮同高，录音行两端的槽位与波形对齐。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ComposerActionButtonSize),
            contentAlignment = Alignment.Center,
        ) {
            VoiceWaveform(modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * 语音波形：柱条铺满中部，随无限动画起伏。
 *
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
private fun VoiceWaveform(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "aiWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
        ),
        label = "aiWavePhase",
    )
    AppRow(
        modifier = modifier.height(32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(40) { index ->
            // 每根柱条按相位错开，模拟语音律动。
            val factor = 0.3f + 0.7f * ((sin(phase + index * 0.7f) + 1f) / 2f)
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp * factor)
                    // 平滑圆角填充：关闭平滑圆角时自动回退为圆弧圆角。
                    .squircleSurface(color = AppColors.onSurfaceVariantSummary, cornerRadius = 2.dp),
            )
        }
    }
}

/**
 * 录音形态中部内容浅色与深色预览：识别文本与波形，两端槽位由输入行提供。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ComposerRecordingBarPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(vertical = SpaceHorizontalLarge),
        ) {
            ComposerCardSurface(expanded = false, contentPadding = PaddingValues(7.dp)) {
                Box(
                    modifier = Modifier.padding(
                        horizontal = ComposerActionButtonSize + SpaceHorizontalSmall,
                    ),
                ) {
                    ComposerRecordingBar(partialText = "帮我打开抖音搜索原神")
                }
            }
        }
    }
}
