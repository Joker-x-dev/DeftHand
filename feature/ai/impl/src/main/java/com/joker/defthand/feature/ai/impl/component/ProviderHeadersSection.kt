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
import com.joker.defthand.core.ui.component.form.AppFormRepeatGroup
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.impl.model.nameRequired
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 自定义请求头编辑区。
 *
 * 默认收起，标题行展示已设置数量；展开后逐行编辑名称与取值，取值由输入卡片自带的密码显隐提供
 * 查看入口，每行可单独删除，末尾提供添加入口。保存时的格式校验由表单页 ViewModel 负责。
 *
 * 输入卡片自带底色，分组行使用页面卡片，二者不相互嵌套。
 *
 * @param enabled 是否允许编辑和增删
 * @param headers 当前请求头列表
 * @param headerError 按行标识与取值标记查询字段错误
 * @param expanded 是否展开
 * @param onExpandedChange 展开状态变更回调
 * @param onAdd 添加请求头回调
 * @param onRemove 删除指定行标识回调
 * @param onNameChange 名称变化回调，参数为行标识与新名称
 * @param onValueChange 取值变化回调，参数为行标识与新取值
 * @author Joker.X
 */
@Composable
internal fun ProviderHeadersSection(
    headers: Map<Int, ProviderCustomHeader>,
    enabled: Boolean = true,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    onNameChange: (Int, String) -> Unit,
    onValueChange: (Int, String) -> Unit,
    headerError: (Int, Boolean) -> String = { _, _ -> "" },
) {
    AppColumn(
        fillMaxWidth = true,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            AppExpandableGroupHeader(
                title = if (headers.isEmpty()) {
                    stringResource(AiImplRes.string.ai_provider_headers_empty)
                } else {
                    stringResource(AiImplRes.string.ai_provider_headers_count, headers.size)
                },
                summary = stringResource(AiImplRes.string.ai_provider_headers_summary),
                expanded = expanded,
                enabled = enabled,
                onExpandedChange = onExpandedChange,
                arrowColor = AppColors.onSurfaceVariantActions,
            )
        }
        AppExpandableGroupContent(expanded = expanded) {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppFormRepeatGroup(headers.entries, rowKey = { it.key }) { _, (id, header) ->
                    ProviderHeaderRow(
                        header = header,
                        nameError = headerError(id, false),
                        valueError = headerError(id, true),
                        enabled = enabled,
                        onNameChange = { value -> onNameChange(id, value) },
                        onValueChange = { value -> onValueChange(id, value) },
                        onRemove = { onRemove(id) },
                    )
                }
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppBasicComponent(
                        title = stringResource(AiImplRes.string.ai_provider_headers_add),
                        titleColor = AppColors.primary,
                        startAction = {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_plus),
                                contentDescription = null,
                                tint = AppColors.primary,
                            )
                        },
                        enabled = enabled,
                        onClick = onAdd,
                    )
                }
            }
        }
    }
}

/**
 * 单行自定义请求头。
 *
 * 名称为明文输入，取值默认遮蔽并由卡片内的眼睛按钮切换明文，删除入口固定在行尾。
 *
 * @param enabled 是否允许编辑和移除当前行
 * @param header 当前请求头
 * @param nameError 名称错误
 * @param valueError 取值错误
 * @param onNameChange 名称变化回调
 * @param onValueChange 取值变化回调
 * @param onRemove 删除回调
 * @author Joker.X
 */
@Composable
private fun ProviderHeaderRow(
    header: ProviderCustomHeader,
    nameError: String,
    valueError: String,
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
                errorMessage = nameError,
                enabled = enabled,
                required = header.nameRequired,
                onValueChange = onNameChange,
                title = stringResource(AiImplRes.string.ai_provider_header_name),
                showClearButton = true,
            )
            AppInputView(
                value = header.value,
                errorMessage = valueError,
                enabled = enabled,
                initialPasswordVisible = false,
                onValueChange = onValueChange,
                title = stringResource(AiImplRes.string.ai_provider_header_value),
                showClearButton = true,
                showPasswordToggle = true,
            )
        }
        AppIconButton(
            material = false,
            enabled = enabled,
            onClick = onRemove,
            modifier = Modifier.padding(start = SpaceHorizontalSmall),
        ) {
            CommonIcon(
                painter = painterResource(CoreRes.drawable.ic_tabler_trash),
                contentDescription = stringResource(AiImplRes.string.ai_provider_header_remove),
                tint = AppColors.onSurfaceVariantActions,
            )
        }
    }
}

/**
 * 自定义请求头编辑区浅色预览与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ProviderHeadersSectionPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            ProviderHeadersSection(
                headers = mapOf(
                    0 to ProviderCustomHeader(name = "X-Api-Version", value = "2024-01-01"),
                    1 to ProviderCustomHeader(name = "HTTP-Referer", value = "https://example.com"),
                ),
                expanded = true,
                onExpandedChange = {},
                onAdd = {},
                onRemove = {},
                onNameChange = { _, _ -> },
                onValueChange = { _, _ -> },
            )
        }
    }
}
