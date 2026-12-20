package com.joker.defthand.feature.ai.impl.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.form.AppFormSection
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppActionWithDividerPreference
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 自定义请求头分组。添加操作直接打开子表单，行内容由页面按稳定标识渲染。
 * @param count 请求头数量
 * @param expanded 是否展开
 * @param enabled 是否可编辑
 * @param onExpandedChange 展开状态变化回调
 * @param onAdd 添加回调
 */
@Composable
internal fun McpHeaderEditor(
    count: Int,
    expanded: Boolean,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAdd: () -> Unit,
) {
    AppFormSection(
        title = stringResource(AiImplRes.string.ai_mcp_headers_summary),
        action = stringResource(AiImplRes.string.ai_mcp_header_add),
        onAction = onAdd.takeIf { enabled },
    ) {
        AppCard {
            if (count == 0) {
                AppBasicComponent(
                    title = stringResource(AiImplRes.string.ai_mcp_headers_empty),
                    enabled = enabled,
                    onClick = onAdd,
                )
            } else {
                AppExpandableGroupHeader(
                    title = stringResource(AiImplRes.string.ai_mcp_headers_count, count),
                    expanded = expanded,
                    onExpandedChange = onExpandedChange,
                    enabled = enabled,
                    arrowColor = AppColors.onSurfaceVariantActions,
                )
            }
        }
    }
}

/**
 * 请求头列表仅显示名称，取值仅在编辑弹层内可见。
 * @param name 请求头名称
 * @param error 行级校验提示
 * @param enabled 是否可编辑
 * @param onEdit 打开编辑表单
 * @param onRemove 删除当前行
 */
@Composable
internal fun McpHeaderRow(
    name: String,
    error: String?,
    enabled: Boolean,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    AppActionWithDividerPreference(
        title = name.ifBlank { stringResource(AiImplRes.string.ai_mcp_header_name) },
        summary = error,
        summaryColor = if (error != null) AppColors.error else null,
        enabled = enabled,
        onClick = onEdit,
        trailing = {
            AppIconButton(
                painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = stringResource(AiImplRes.string.ai_mcp_header_remove),
                iconSize = SizeIconAction,
                tint = AppColors.onSurfaceSecondary,
                material = false,
                enabled = enabled,
                onClick = onRemove,
            )
        },
    )
}

/** 请求头分组与独立删除按钮预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun McpHeaderEditorPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            McpHeaderEditor(count = 1, expanded = true, enabled = true, onExpandedChange = {}, onAdd = {})
            AppCard {
                McpHeaderRow(name = "X-Tenant", error = null, enabled = true, onEdit = {}, onRemove = {})
            }
        }
    }
}
