package com.joker.defthand.feature.voicecontrol.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.squircleShape
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.voicecontrol.impl.R

/** 主视觉卡片高度。 */
private val HeroHeight = 220.dp

/**
 * 语音操控主视觉卡片。
 *
 * 渐变背景与顶部高光延续 COUI 关于页的主视觉结构，承载标题、当前操控范围与唯一主按钮；
 * 渐变使用主题紫、主题色与青色令牌，深浅色主题均保持同一层级对比。
 *
 * @param targetLabel 当前操控范围说明
 * @param actionLabel 主按钮文案
 * @param enabled 主按钮是否可点击
 * @param onClick 主按钮点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun VoiceControlHeroCard(
    targetLabel: String,
    actionLabel: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 主题渐变：紫到主题色再到青色，与关于页主视觉同源。
    val background = Brush.linearGradient(
        colors = listOf(AppColors.gradientViolet, AppColors.primary, AppColors.gradientCyan),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(HeroHeight)
            .clip(squircleShape(RadiusExtraLarge))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        // 左上角柔和高光，模拟品牌主视觉的亮部层次。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(AppColors.onAccent.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset.Zero,
                        radius = 900f,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacePaddingLarge),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppText(
                text = stringResource(R.string.voicecontrol_hero_title),
                style = AppTextStyles.title1,
                color = AppColors.onAccent,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(SpaceVerticalSmall))
            AppText(
                text = targetLabel,
                level = AppTextLevel.SECONDARY,
                color = AppColors.onAccent.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(SpaceVerticalLarge))
            AppTextButton(
                text = actionLabel,
                onClick = onClick,
                enabled = enabled,
                tone = AppTextButtonTone.FILLED,
                containerColor = AppColors.onAccent.copy(alpha = 0.22f),
                contentColor = AppColors.onAccent,
            )
        }
    }
}

/**
 * 主视觉卡片浅色 + 深色预览。
 */
@ComponentPreviewLightAndDark
@Composable
private fun VoiceControlHeroCardPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            VoiceControlHeroCard(
                targetLabel = "仅操控「便签」",
                actionLabel = "开始操控",
                enabled = true,
                onClick = {},
            )
        }
    }
}
