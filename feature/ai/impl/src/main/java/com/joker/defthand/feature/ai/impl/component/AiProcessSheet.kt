package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.ToolAnswerLabels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall as VXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SizeIconInline
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.feature.ai.api.model.AiChatKind
import com.joker.defthand.feature.ai.api.model.AiRunOutcome
import com.joker.defthand.feature.ai.api.model.AiRunSummary
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.api.model.AiMessage

/**
 * 任务执行过程的底部弹出层。
 *
 * 统一通过 [AppBottomSheetState] 打开，内容即 [AiProcessTimeline]；主对话只保留一行摘要，
 * 完整时间线在这里按「汇总 → 逐步」的顺序滚动查看。
 *
 * @author Joker.X
 */

/** 折叠过渡毫秒数：与项目内其它展开动画保持同一节奏。 */
private const val FOLD_MILLIS = 220

/** 折叠过渡的高度动画规格。 */
private val FoldSizeSpec: FiniteAnimationSpec<IntSize> =
    tween(durationMillis = FOLD_MILLIS, easing = FastOutSlowInEasing)

/** 折叠过渡的透明度动画规格。 */
private val FoldFadeSpec: FiniteAnimationSpec<Float> =
    tween(durationMillis = FOLD_MILLIS, easing = FastOutSlowInEasing)

object AiProcessSheet {

    /**
     * 打开执行过程弹层。
     *
     * @param pageContext 消息页组合环境，供截图与查看页配对
     * @param messages 本轮的过程消息（思考与步骤）
     * @param run 当前运行态，非空时使用其中的汇总与终态
     * @param resolveImage 相对路径到文件的解析器
     * @param onPreviewImage 查看大图回调
     * @author Joker.X
     */
    fun show(
        pageContext: CompositionLocalContext,
        messages: List<AiMessage>,
        run: AiRunSnapshot? = null,
        resolveImage: (String?) -> java.io.File? = { null },
        onPreviewImage: (java.io.File) -> Unit = {},
    ) {
        AppBottomSheetState.showContent(
            content = {
                CompositionLocalProvider(pageContext) {
                    AiProcessTimeline(
                        messages = messages,
                        summary = run?.summary,
                        outcome = run?.outcome,
                        resolveImage = resolveImage,
                        onPreviewImage = { file ->
                            // 全屏查看在页面栈中打开，先收起弹层避免遮挡查看页。
                            AppBottomSheetState.hide()
                            onPreviewImage(file)
                        },
                    )
                }
            },
            title = AppBottomSheetState.resolveString(AiRes.string.ai_process_detail_title),
            onDismissRequest = { AppBottomSheetState.hide() },
            options = AppSheetOptions(
                // 内容自带左右边距与底部安全区，弹层不再重复留白。
                insideMargin = DpSize.Zero,
            ),
        )
    }
}

/**
 * 执行过程时间线。
 *
 * 顶部是整轮汇总，其下按时间顺序还原「思考 → 步骤」；内容较长时在弹层内独立滚动，
 * 底部按安全绘制区预留，末项不会被手势条遮挡。
 *
 * @param messages 过程消息
 * @param summary 运行态汇总，为空时按消息推导
 * @param outcome 运行终态，历史轮次为空
 * @param resolveImage 相对路径到文件的解析器
 * @param onPreviewImage 查看大图回调
 * @author Joker.X
 */
@Composable
fun AiProcessTimeline(
    messages: List<AiMessage>,
    summary: AiRunSummary? = null,
    outcome: AiRunOutcome? = null,
    resolveImage: (String?) -> java.io.File? = { null },
    onPreviewImage: (java.io.File) -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
//            top = SpaceVerticalSmall,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        item(key = "run-summary") {
            // 运行态汇总为空说明不是本轮，历史会话回看时按消息推导。
            val effective = summary?.takeIf { it.stepCount > 0 } ?: summaryOf(messages)
            RunSummaryCard(summary = effective, outcome = outcome)
        }
        items(messages, key = { it.id }) { message ->
            when (message.kind) {
                AiChatKind.THINKING -> ThinkingItem(message)
                AiChatKind.STEP -> StepItem(
                    message = message,
                    resolveImage = resolveImage,
                    onPreviewImage = onPreviewImage,
                )
                else -> Unit
            }
        }
    }
}

/**
 * 详情里的思考小节。
 *
 * 默认折叠为一行摘要，展开后按引用块展示全文；思考文本量通常远大于结论。
 *
 * @param message 思考消息
 * @author Joker.X
 */
@Composable
private fun ThinkingItem(message: AiMessage) {
    var expanded by rememberSaveable(message.id) { mutableStateOf(false) }
    AppColumn {
        AppRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ShapeSmall)
                .clickable { expanded = !expanded },
        ) {
            Box(
                modifier = Modifier
                    .width(SpaceHorizontalXLarge)
                    .height(SpaceHorizontalXLarge)
                    .clip(ShapeCircle)
                    .background(AppColors.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                CommonIcon(
                    painter = painterResource(CoreRes.drawable.ic_tabler_brain),
                    size = SizeIconInline,
                    tint = AppColors.onSecondaryContainer,
                )
            }
            HS()
            AppText(
                text = stringResource(
                    AiRes.string.ai_process_thinking_title,
                    (message.durationMs / 1000L).coerceAtLeast(0L),
                ),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurface,
                modifier = Modifier.weight(1f),
            )
            AppText(
                text = stringResource(
                    if (expanded) AiRes.string.ai_process_collapse else AiRes.string.ai_process_expand,
                ),
                level = AppTextLevel.CAPTION,
                color = AppColors.primary,
            )
            FoldChevron(expanded = expanded)
        }
        // 展开时高度与淡入同步过渡，避免文字瞬间把列表顶开。
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = FoldSizeSpec) + fadeIn(animationSpec = FoldFadeSpec),
            exit = shrinkVertically(animationSpec = FoldSizeSpec) + fadeOut(animationSpec = FoldFadeSpec),
        ) {
            AppColumn {
                VXS()
                AppText(
                    text = ToolAnswerLabels.render(message.content, thinking = true).ifBlank {
                        stringResource(AiRes.string.ai_chat_thinking_placeholder)
                    },
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = SpaceHorizontalXLarge),
                )
            }
        }
    }
}
