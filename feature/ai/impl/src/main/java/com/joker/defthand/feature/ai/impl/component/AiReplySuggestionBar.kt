package com.joker.defthand.feature.ai.impl.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.HorizontalScroll
import com.joker.defthand.core.designsystem.component.SpaceHorizontalXSmall as HXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.RadiusExtraLarge
import com.joker.defthand.core.designsystem.theme.SizeChipHeight
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.model.AiReplySuggestions
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults

/**
 * 运行结束后的推荐回复条。
 *
 * 展示在最后一条助手消息下方、输入栏上方：对话建议点击后预填输入框，动作建议点击后直接执行。
 * 所有标签保持单行，超出屏幕宽度时横向滚动，不换行堆叠。
 *
 * @param suggestions 推荐回复内容
 * @param onConversationClick 对话建议点击回调，参数为建议原文
 * @param onActionClick 动作建议点击回调
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun AiReplySuggestionBar(
    suggestions: AiReplySuggestions,
    onConversationClick: (String) -> Unit,
    onActionClick: (AiReplySuggestionAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!suggestions.hasContent) return
    HorizontalScroll(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SpaceHorizontalLarge, vertical = SpaceVerticalXSmall),
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
    ) {
        suggestions.conversation.forEach { text ->
            AiReplySuggestionChip(
                text = text,
                emphasized = false,
                onClick = { onConversationClick(text) },
            )
        }
        suggestions.actions.forEach { action ->
            AiReplySuggestionChip(
                text = stringResource(actionLabel(action)),
                iconRes = actionIcon(action),
                emphasized = true,
                onClick = { onActionClick(action) },
            )
        }
    }
}

/**
 * 单个推荐标签。
 *
 * 对话建议使用次级容器底色，动作建议使用主色容器底色以区分「只预填」与「直接执行」；
 * 动作建议在前置位置给出图标，标明落库为录制还是转成规则。
 *
 * @param text 标签文案
 * @param iconRes 前置图标资源，为空时只显示文案
 * @param emphasized 是否强调为可执行动作
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
private fun AiReplySuggestionChip(
    text: String,
    @DrawableRes iconRes: Int? = null,
    emphasized: Boolean,
    onClick: () -> Unit,
) {
    // 按钮使用 cornerRadius 参数，AppButton 未暴露该能力，保留 COUI Button。
    Button(
        onClick = onClick,
        cornerRadius = RadiusExtraLarge,
        minHeight = SizeChipHeight,
        insideMargin = PaddingValues(
            horizontal = SpaceHorizontalMedium,
            vertical = SpaceVerticalSmall,
        ),
        colors = ButtonDefaults.buttonColors(
            color = if (emphasized) AppColors.primaryContainer else AppColors.surfaceContainer,
            contentColor = if (emphasized) {
                AppColors.onPrimaryContainer
            } else {
                AppColors.onSurface
            },
        ),
    ) {
        if (iconRes != null) {
            CommonIcon(
                resId = iconRes,
                contentDescription = null,
                size = SizeIconInline,
            )
            HXS()
        }
        AppText(
            text = text,
            level = AppTextLevel.CAPTION,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 动作建议的文案资源。
 *
 * @param action 动作建议
 * @return 字符串资源 id
 * @author Joker.X
 */
private fun actionLabel(action: AiReplySuggestionAction): Int = when (action) {
    AiReplySuggestionAction.CONVERT_TO_MACRO -> AiRes.string.ai_convert_to_macro
    AiReplySuggestionAction.CONVERT_TO_RULE -> AiRes.string.ai_convert_to_rule
}

/**
 * 动作建议的图标资源。
 *
 * 转存为录制落在录制库，取磁盘存取语义；转为规则落在规则库，取自动化语义。
 *
 * @param action 动作建议
 * @return 图标资源 id
 * @author Joker.X
 */
@DrawableRes
private fun actionIcon(action: AiReplySuggestionAction): Int = when (action) {
    AiReplySuggestionAction.CONVERT_TO_MACRO -> AiImplRes.drawable.ic_tabler_device_floppy
    AiReplySuggestionAction.CONVERT_TO_RULE -> AiImplRes.drawable.ic_tabler_automation
}

/**
 * 推荐回复条预览（浅色 + 深色）。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AiReplySuggestionBarPreview() {
    AppTheme {
        AiReplySuggestionBar(
            suggestions = AiReplySuggestions(
                conversation = listOf("换成更短的版本", "把步骤整理成清单"),
                actions = listOf(
                    AiReplySuggestionAction.CONVERT_TO_MACRO,
                    AiReplySuggestionAction.CONVERT_TO_RULE,
                ),
            ),
            onConversationClick = {},
            onActionClick = {},
        )
    }
}
