package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall as HS
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall as VXS
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeCircle
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.AiChatKind
import com.joker.defthand.feature.ai.api.model.AiChatMessageStatus
import com.joker.defthand.feature.ai.api.model.AiChatRole
import com.joker.defthand.feature.ai.api.model.AiMessage
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.model.AiToolTraceFormatter
import com.joker.defthand.feature.ai.impl.model.AiTraceLabels
import com.joker.defthand.feature.ai.impl.model.TraceField

/** 步骤图标徽标直径。 */
private val StepBadgeSize = 28.dp

/** 子代理层级每层额外的缩进。 */
private val StepDepthIndent = 16.dp

/**
 * 一个执行步骤。
 *
 * 左侧徽标使用工具图标而不是序号；标题是中文动作，参数与结果只展示中文键名与中文值，
 * 原始 JSON 收进默认收起的「查看原始数据」。
 *
 * @param message 步骤消息
 * @param resolveImage 相对路径到文件的解析器
 * @param onPreviewImage 查看大图回调
 * @author Joker.X
 */
@Composable
internal fun StepItem(
    message: AiMessage,
    resolveImage: (String?) -> java.io.File?,
    onPreviewImage: (java.io.File) -> Unit,
) {
    val toolName = message.toolName.orEmpty()
    val summary = remember(message.id, message.content, message.result, message.success) {
        ProcessStepSummaryFormatter.format(
            arguments = message.content,
            result = message.result,
            success = message.success,
        )
    }
    val title = remember(toolName, message.content, message.action) {
        if (toolName.isNotBlank()) {
            AiToolTraceFormatter.actionLabel(toolName, message.content)
        } else {
            message.action?.takeIf { it.isNotBlank() } ?: AiTraceLabels.UNKNOWN_ACTION
        }
    }
    val resultFields = remember(message.id, message.result, message.success, summary.error) {
        if (summary.error != null) {
            val reason = AiToolTraceFormatter.failureReason(message.result)
                ?: summary.error?.message
            listOfNotNull(reason?.let { value -> TraceField(key = "结果", value = value) })
        } else {
            summary.result
        }
    }
    val indent = Modifier.padding(
        start = StepBadgeSize + SpaceHorizontalSmall + StepDepthIndent * message.depth,
    )
    Column(modifier = Modifier.padding(start = StepDepthIndent * message.depth)) {
        AppRow {
            StepToolBadge(toolName = toolName, success = message.success)
            HS()
            AppText(
                text = title,
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HS()
            StepStatusChip(success = message.success, code = null)
        }
        if (summary.arguments.isNotEmpty()) {
            VXS()
            SectionLabel(text = stringResource(AiRes.string.ai_process_step_params), modifier = indent)
            AppColumn(modifier = indent) {
                summary.arguments.forEach { field -> FieldRow(field = field) }
            }
        }
        if (resultFields.isNotEmpty()) {
            VXS()
            SectionLabel(text = stringResource(AiRes.string.ai_process_step_result), modifier = indent)
            AppColumn(modifier = indent) {
                resultFields.forEach { field -> FieldRow(field = field) }
            }
        }
        if (message.modelMs > 0L || message.actionMs > 0L) {
            VXS()
            AppRow(
                modifier = indent,
                horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
            ) {
                if (message.modelMs > 0L) {
                    MetaChip(
                        text = stringResource(
                            AiRes.string.ai_process_step_model_ms,
                            durationText(message.modelMs),
                        ),
                    )
                }
                if (message.actionMs > 0L) {
                    MetaChip(
                        text = stringResource(
                            AiRes.string.ai_process_step_action_ms,
                            durationText(message.actionMs),
                        ),
                    )
                }
            }
        }
        val imageFile = remember(message.imagePath) { resolveImage(message.imagePath) }
        if (imageFile != null) {
            VXS()
            StepScreenshotSection(
                file = imageFile,
                onPreview = { onPreviewImage(imageFile) },
                modifier = indent,
            )
        }
    }
}

/**
 * 步骤左侧的工具图标徽标。
 *
 * @param toolName 原始工具名
 * @param success 是否成功
 * @author Joker.X
 */
@Composable
private fun StepToolBadge(toolName: String, success: Boolean?) {
    val tint = when (success) {
        true -> AppColors.primary
        false -> AppColors.error
        null -> AppColors.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .width(StepBadgeSize)
            .height(StepBadgeSize)
            .clip(ShapeCircle)
            .background(AppColors.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        CommonIcon(
            painter = painterResource(
                if (toolName.isBlank()) {
                    AiToolDisplay.icon(AiTraceLabels.UNKNOWN_ACTION)
                } else {
                    AiToolDisplay.icon(toolName)
                },
            ),
            contentDescription = null,
            size = TraceHeaderIconSize,
            tint = tint,
        )
    }
}

/**
 * 执行步骤条目浅色/深色预览。
 *
 * 依次展示成功与失败的顶层步骤，不解析截图路径。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun StepItemPreview() {
    AppTheme {
        AppColumn(modifier = Modifier.background(AppColors.background)) {
            StepItem(
                message = PreviewStepMessage,
                resolveImage = { null },
                onPreviewImage = {},
            )
            StepItem(
                message = PreviewFailedStepMessage,
                resolveImage = { null },
                onPreviewImage = {},
            )
        }
    }
}

/** 成功步骤预览数据。 */
private val PreviewStepMessage = AiMessage(
    id = "preview-step-1",
    conversationId = "preview-conversation",
    seq = 1,
    role = AiChatRole.ASSISTANT,
    kind = AiChatKind.STEP,
    content = """{"index":3,"observation_id":"preview"}""",
    status = AiChatMessageStatus.DONE,
    action = "点击元素",
    toolName = "tap_element",
    result = """{"ok":true,"package_name":"com.miui.calculator"}""",
    success = true,
)

/** 失败步骤预览数据。 */
private val PreviewFailedStepMessage = AiMessage(
    id = "preview-step-2",
    conversationId = "preview-conversation",
    seq = 2,
    role = AiChatRole.ASSISTANT,
    kind = AiChatKind.STEP,
    content = """{"action":"navigate","url":"https://news.google.com/"}""",
    status = AiChatMessageStatus.FAILED,
    action = "打开网页",
    toolName = "browser_use",
    result = """{"ok":false,"code":"BROWSER_NAVIGATION_TIMEOUT","message":"页面加载超时"}""",
    success = false,
    actionMs = 25_000L,
)
