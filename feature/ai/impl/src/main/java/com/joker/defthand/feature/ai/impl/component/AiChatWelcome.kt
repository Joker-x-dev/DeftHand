package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.SpaceVerticalMedium as VM
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.LogoIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.animation.EnterAnimation
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 空会话内容：品牌标识、问候语与推荐任务，整体垂直居中。
 *
 * @param onPick 推荐任务选择回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiEmptyChatContent(
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpaceHorizontalLarge),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            EnterAnimation(index = 0) { AiBrandHero() }
            VM()
            EnterAnimation(index = 1, offset = SpaceVerticalSmall) {
                AiSuggestionChips(onPick = onPick)
            }
        }
    }
}

/**
 * 品牌引导：方形标识、名称与问候语。
 *
 * @author Joker.X
 */
@Composable
private fun AiBrandHero() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        ) {
            LogoIcon(size = 32.dp)
            AppText(
                text = stringResource(AiRes.string.ai_brand_name),
                style = AppTextStyles.body1.copy(fontWeight = FontWeight.Medium),
                color = AppColors.onSurface,
            )
        }
        VM()
        AppText(
            text = stringResource(AiRes.string.ai_idle_prompt),
            style = AppTextStyles.body1.copy(fontSize = 20.sp),
            color = AppColors.onSurface,
        )
    }
}

/**
 * 推荐任务标签，点击后填入输入框。
 *
 * @param onPick 任务选择回调
 * @author Joker.X
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiSuggestionChips(onPick: (String) -> Unit) {
    val suggestions = listOf(
        AiRes.string.ai_suggestion_drink,
        AiRes.string.ai_suggestion_news,
        AiRes.string.ai_suggestion_clock,
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        suggestions.forEach { resId ->
            val text = stringResource(resId)
            Box(
                modifier = Modifier
                    .clip(ShapeCircle)
                    .background(AppColors.surfaceContainer)
                    .border(width = 1.dp, color = AppColors.dividerLine, shape = ShapeCircle)
                    .clickable { onPick(text) }
                    .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalMedium),
            ) {
                AppText(text = text, level = AppTextLevel.SECONDARY, color = AppColors.onSurface)
            }
        }
    }
}

/**
 * 空对话欢迎区浅色/深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiEmptyChatContentPreview() {
    AppTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.background),
        ) {
            AiEmptyChatContent(onPick = {})
        }
    }
}
