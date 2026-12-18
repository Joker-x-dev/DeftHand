package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 输入胶囊的文本框。
 *
 * 收起态单行、展开态最多六行；形态切换只改变行数与最小高度，
 * 文本内容、光标与聚焦由同一个文本框实例承载。
 *
 * @param task 任务输入
 * @param onTaskChange 任务输入变化回调
 * @param interactionSource 输入交互源
 * @param expanded 是否展开
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ComposerTextEntry(
    task: String,
    onTaskChange: (String) -> Unit,
    interactionSource: MutableInteractionSource,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    // 整行都可点击聚焦：文本框本身只有文字宽度，右侧空白原本无法唤起键盘。
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ComposerActionButtonSize)
            .pointerInput(Unit) {
                detectTapGestures { focusRequester.requestFocus() }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = task,
            onValueChange = onTaskChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester),
            textStyle = AppTextStyles.body1.copy(color = AppColors.onSurface),
            cursorBrush = SolidColor(AppColors.primary),
            maxLines = if (expanded) 6 else 1,
            interactionSource = interactionSource,
            decorationBox = { innerTextField ->
                if (task.isEmpty()) {
                    AppText(
                        text = stringResource(AiRes.string.ai_composer_hint),
                        level = AppTextLevel.BODY,
                        color = AppColors.onSurfaceVariantSummary,
                        // 收起态保持单行省略：窄屏下两侧槽位压缩文字宽度，占位符换行会撑高胶囊。
                        maxLines = if (expanded) 6 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                innerTextField()
            },
        )
    }
}

/**
 * 文本框浅色与深色预览：收起单行与展开多行。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ComposerTextEntryPreview() {
    AppTheme {
        AppColumn(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
        ) {
            ComposerTextEntry(
                task = "每天早上9点帮我推送AI行业动态",
                onTaskChange = {},
                interactionSource = remember { MutableInteractionSource() },
                expanded = false,
                modifier = Modifier.fillMaxWidth(),
            )
            Box(modifier = Modifier.heightIn(min = 40.dp)) {
                ComposerTextEntry(
                    task = "每天早上9点帮我推送AI行业动态，另外把昨天的科技新闻整理成三条摘要",
                    onTaskChange = {},
                    interactionSource = remember { MutableInteractionSource() },
                    expanded = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
