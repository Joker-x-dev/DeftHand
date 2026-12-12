package com.joker.defthand.feature.ai.impl.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.component.SpaceVerticalSmall as VS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeMedium
import com.joker.defthand.core.designsystem.theme.SizeIconCompact
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.feature.ai.impl.R as ImplRes
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 引用块。
 *
 * 聊天中的顶层引用常承载模型拟好的回复话术或核心摘录，采用轻底色便签容器与细边条；
 * 嵌套引用只保留细内线，避免多层底色叠加显得笨重。
 *
 * @param block 引用块
 * @param scope 渲染上下文
 * @author Joker.X
 */
@Composable
internal fun MarkdownQuoteBlock(block: MarkdownQuote, scope: MarkdownRenderScope) {
    val style = scope.style
    val barColor = style.quoteBarColor
    val quotedScope = remember(scope) { scope.quoted() }
    val quoteModifier = if (scope.inQuote) {
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val width = 2.dp.toPx()
                drawLine(
                    color = barColor,
                    start = Offset(width / 2, width / 2),
                    end = Offset(width / 2, size.height - width / 2),
                    strokeWidth = width,
                    cap = StrokeCap.Round,
                )
            }
            .padding(start = SpaceHorizontalMedium)
    } else {
        Modifier
            .fillMaxWidth()
            .clip(ShapeMedium)
            .background(style.quoteBackground)
            .drawBehind {
                drawRect(
                    color = barColor,
                    size = Size(2.5.dp.toPx(), size.height),
                )
            }
            .padding(
                start = SpaceHorizontalMedium,
                end = SpaceHorizontalMedium,
                top = SpaceVerticalSmall,
                bottom = SpaceVerticalSmall,
            )
    }
    MarkdownBlockColumn(
        blocks = block.blocks,
        scope = quotedScope,
        compact = false,
        modifier = quoteModifier,
    )
}

/**
 * 提示块。
 *
 * @param block 提示块
 * @param scope 渲染上下文
 * @author Joker.X
 */
@Composable
internal fun MarkdownAlertBlock(block: MarkdownAlert, scope: MarkdownRenderScope) {
    val accent = block.kind.accentColor()
    val fillAlpha = if (scope.style.isDark) 0.10f else 0.055f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeMedium)
            .background(accent.copy(alpha = fillAlpha))
            .border(SpaceDivider, accent.copy(alpha = 0.20f), ShapeMedium)
            .padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CommonIcon(
                painter = painterResource(block.kind.icon),
                contentDescription = null,
                size = SizeIconCompact,
                tint = accent,
            )
            HS()
            AppText(
                text = stringResource(block.kind.label),
                style = AppTextStyles.body2.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Bold),
                color = accent,
            )
        }
        if (block.blocks.isNotEmpty()) {
            VS()
            MarkdownBlockColumn(blocks = block.blocks, scope = scope, compact = false)
        }
    }
}

/**
 * 提示类型的图标资源。
 *
 * @author Joker.X
 */
private val MarkdownAlertKind.icon: Int
    get() = when (this) {
        MarkdownAlertKind.Note -> ImplRes.drawable.ic_tabler_info_circle
        MarkdownAlertKind.Tip -> CoreRes.drawable.ic_tabler_sparkles
        MarkdownAlertKind.Important -> ImplRes.drawable.ic_tabler_bolt
        MarkdownAlertKind.Warning -> AiRes.drawable.ic_tabler_exclamation_mark
        MarkdownAlertKind.Caution -> CoreRes.drawable.ic_tabler_x
    }

/**
 * 提示类型的标题文案资源。
 *
 * @author Joker.X
 */
private val MarkdownAlertKind.label: Int
    get() = when (this) {
        MarkdownAlertKind.Note -> ImplRes.string.ai_markdown_alert_note
        MarkdownAlertKind.Tip -> ImplRes.string.ai_markdown_alert_tip
        MarkdownAlertKind.Important -> ImplRes.string.ai_markdown_alert_important
        MarkdownAlertKind.Warning -> ImplRes.string.ai_markdown_alert_warning
        MarkdownAlertKind.Caution -> ImplRes.string.ai_markdown_alert_caution
    }

/**
 * 提示类型的强调色。
 *
 * @return 提示图标与标题使用的颜色
 * @author Joker.X
 */
@Composable
private fun MarkdownAlertKind.accentColor(): Color = when (this) {
    MarkdownAlertKind.Note -> AppColors.primary
    MarkdownAlertKind.Tip -> AppColors.ruleAccent
    MarkdownAlertKind.Important -> AppColors.aiAccent
    MarkdownAlertKind.Warning -> AppColors.onWarningContainer
    MarkdownAlertKind.Caution -> AppColors.error
}
