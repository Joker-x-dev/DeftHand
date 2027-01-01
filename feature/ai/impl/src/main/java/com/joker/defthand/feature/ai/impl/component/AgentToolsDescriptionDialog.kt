package com.joker.defthand.feature.ai.impl.component


import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.ui.component.dialog.AppDialog
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.preview.AgentToolsPreviewData
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogButtonBarAction
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolRequirementHint
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 工具说明弹窗。
 *
 * 展示工具说明与当前能力提示；说明过长时在弹窗内滚动，不依赖页面滚动位置。
 *
 * @param tool 当前打开说明的工具，null 时关闭
 * @param onDismiss 关闭回调
 * @author Joker.X
 */
@Composable
internal fun ToolDescriptionDialog(
    tool: AiToolItem?,
    onDismiss: () -> Unit,
) {
    tool ?: return
    val requirement = tool.requirementHint?.let { hint -> stringResource(requirementHintText(hint)) }
    val body = listOfNotNull(tool.description.takeIf { tool.name !in tool.actionNames } ?: AiToolDisplay.summary(tool), requirement).joinToString("\n\n")
    AppDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = AiToolDisplay.name(tool.name),
        customContent = {
            AppColumn(
                modifier = Modifier.heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalLarge),
            ) {
                AppText(
                    text = body,
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                )
            }
        },
        content = {
            DialogButtonBar(
                negative = null,
                positive = DialogButtonBarAction(
                    text = stringResource(AiImplRes.string.ai_tools_info_close),
                    recommended = true,
                    onClick = onDismiss,
                ),
            )
        },
    )
}

/**
 * 工具说明弹窗浅色与深色预览：带能力提示的工具。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ToolDescriptionDialogPreview() {
    val tool = AgentToolsPreviewData.tool(
        name = "get_logcat",
        description = "有界读取并过滤最近的系统日志，用于定位应用异常。",
        enabled = false,
        implemented = true,
        hint = AiToolRequirementHint.ROOT_REQUIRED,
    )
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            ToolDescriptionDialog(tool = tool, onDismiss = {})
        }
    }
}
