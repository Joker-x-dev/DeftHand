package com.joker.defthand.feature.ai.impl.component

import com.joker.defthand.feature.ai.impl.model.ToolAnswerLabels

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.model.TraceField

/** 字段键名列宽。 */
private val FieldKeyWidth = 72.dp

/**
 * 参数与结果的小节标题。
 *
 * @param text 标题文本
 * @param modifier 外部修饰
 * @author Joker.X
 */
@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    AppText(
        text = text,
        level = AppTextLevel.LABEL,
        color = AppColors.onSurfaceVariantSummary,
        modifier = modifier,
    )
}

/**
 * 一行中文字段。
 *
 * 键名与值都使用正文样式，中文键名不需要等宽字体。
 *
 * @param field 中文字段
 * @author Joker.X
 */
@Composable
internal fun FieldRow(field: TraceField) {
    AppRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = SpaceVerticalXSmall),
    ) {
        AppText(
            text = field.key,
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
            modifier = Modifier.width(FieldKeyWidth),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        HS()
        AppText(
            text = ToolAnswerLabels.render(field.value),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
