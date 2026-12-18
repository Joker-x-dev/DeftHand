package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * MCP 服务器自定义请求头编辑区。
 *
 * 默认收起并展示已设置数量；展开后逐行编辑名称与取值。取值属于密钥类内容，由输入卡片自带的
 * 密码显隐提供查看入口，每行可单独删除。校验失败的行以错误色标记删除图标，使提示与输入位置对应。
 * 名称的保留字与字符集规则由表单校验统一裁决，本组件只负责输入与展示。
 *
 * 输入卡片自带底色，分组行使用弹层卡片，二者不相互嵌套。
 *
 * @param headers 请求头列表
 * @param errorIndex 出错请求头下标，-1 表示没有行级错误
 * @param expanded 是否展开
 * @param enabled 是否可编辑
 * @param onExpandedChange 展开状态变化回调
 * @param onAdd 添加回调
 * @param onRemove 删除回调
 * @param onNameChange 名称变化回调，参数为下标与新名称
 * @param onValueChange 取值变化回调，参数为下标与新取值
 * @author Joker.X
 */
@Composable
internal fun McpHeaderEditor(
    headers: List<ProviderCustomHeader>,
    errorIndex: Int,
    expanded: Boolean,
    enabled: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    onNameChange: (Int, String) -> Unit,
    onValueChange: (Int, String) -> Unit,
) {
    AppColumn(
        fillMaxWidth = true,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            AppExpandableGroupHeader(
                title = if (headers.isEmpty()) {
                    stringResource(AiImplRes.string.ai_mcp_headers_empty)
                } else {
                    stringResource(AiImplRes.string.ai_mcp_headers_count, headers.size)
                },
                summary = stringResource(AiImplRes.string.ai_mcp_headers_summary),
                expanded = expanded,
                onExpandedChange = onExpandedChange,
                enabled = enabled,
                // 与设置行尾部图标保持同一语义色
                arrowColor = AppColors.onSurfaceVariantActions,
            )
        }
        AppExpandableGroupContent(expanded = expanded) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                headers.forEachIndexed { index, header ->
                    McpHeaderRow(
                        header = header,
                        invalid = index == errorIndex,
                        enabled = enabled,
                        onNameChange = { value -> onNameChange(index, value) },
                        onValueChange = { value -> onValueChange(index, value) },
                        onRemove = { onRemove(index) },
                    )
                }
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppBasicComponent(
                        title = stringResource(AiImplRes.string.ai_mcp_header_add),
                        titleColor = AppColors.primary,
                        enabled = enabled,
                        onClick = onAdd,
                        startAction = {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                                contentDescription = null,
                                tint = AppColors.primary,
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * 单行自定义请求头。
 *
 * 名称是普通文本，取值默认遮蔽并由卡片内的眼睛按钮切换明文；删除入口固定在行尾，避免误触输入区。
 *
 * @param header 请求头
 * @param invalid 该行是否存在校验错误
 * @param enabled 是否可编辑
 * @param onNameChange 名称变化回调
 * @param onValueChange 取值变化回调
 * @param onRemove 删除回调
 * @author Joker.X
 */
@Composable
private fun McpHeaderRow(
    header: ProviderCustomHeader,
    invalid: Boolean,
    enabled: Boolean,
    onNameChange: (String) -> Unit,
    onValueChange: (String) -> Unit,
    onRemove: () -> Unit,
) {
    AppRow(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall),
        ) {
            AppInputView(
                value = header.name,
                onValueChange = onNameChange,
                title = stringResource(AiImplRes.string.ai_mcp_header_name),
                enabled = enabled,
                showClearButton = true,
            )
            AppInputView(
                value = header.value,
                onValueChange = onValueChange,
                title = stringResource(AiImplRes.string.ai_mcp_header_value),
                enabled = enabled,
                showClearButton = true,
                showPasswordToggle = true,
            )
        }
        AppIconButton(
            onClick = onRemove,
            modifier = Modifier.padding(start = SpaceHorizontalSmall),
            enabled = enabled,
        ) {
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = stringResource(AiImplRes.string.ai_mcp_header_remove),
                tint = if (invalid) AppColors.error else AppColors.onSurfaceVariantActions,
            )
        }
    }
}

/**
 * 自定义请求头编辑区浅色与深色预览。
 *
 * 展开状态展示两行请求头，用于检查输入卡片、密码显隐、删除入口与分组卡片的间距。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpHeaderEditorPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            McpHeaderEditor(
                headers = listOf(
                    ProviderCustomHeader(name = "X-Tenant", value = "acme"),
                    ProviderCustomHeader(name = "X-Trace-Id", value = "trace-123"),
                ),
                errorIndex = -1,
                expanded = true,
                enabled = true,
                onExpandedChange = {},
                onAdd = {},
                onRemove = {},
                onNameChange = { _, _ -> },
                onValueChange = { _, _ -> },
            )
        }
    }
}
