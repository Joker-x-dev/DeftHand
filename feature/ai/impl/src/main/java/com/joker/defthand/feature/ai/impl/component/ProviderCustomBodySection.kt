package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomBodyCodec
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.customBodyError

/**
 * 自定义请求体 JSON 编辑区。
 *
 * 收起时展示字段数量或格式错误状态；展开后为多行 JSON 输入、校验说明与格式化入口。
 * 保留字段由 [ProviderCustomBodyCodec] 校验，实际请求合并只写入安全字段。
 *
 * @param customBodyJson 当前 JSON 文本
 * @param expanded 是否展开
 * @param onExpandedChange 展开状态变化回调
 * @param onValueChange 文本变化回调
 * @param onFormat 格式化回调
 */
@Composable
internal fun ProviderCustomBodySection(
    customBodyJson: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onValueChange: (String) -> Unit,
    onFormat: () -> Unit,
) {
    val parsed = remember(customBodyJson) { ProviderCustomBodyCodec.parseJsonObject(customBodyJson) }
    val invalid = parsed is ProviderCustomBodyCodec.ParseResult.Invalid
    val title = when (parsed) {
        is ProviderCustomBodyCodec.ParseResult.Valid -> if (parsed.entries.isEmpty()) {
            stringResource(AiImplRes.string.ai_provider_custom_body_unset)
        } else {
            stringResource(AiImplRes.string.ai_provider_custom_body_count, parsed.entries.size)
        }
        is ProviderCustomBodyCodec.ParseResult.Invalid -> stringResource(AiImplRes.string.ai_provider_custom_body_invalid_title)
    }
    AppColumn(fillMaxWidth = true, verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            AppExpandableGroupHeader(
                title = title,
                summary = stringResource(AiImplRes.string.ai_provider_custom_body_summary),
                expanded = expanded,
                onExpandedChange = onExpandedChange,
                arrowColor = if (invalid) AppColors.error else AppColors.onSurfaceVariantActions,
            )
        }
        AppExpandableGroupContent(expanded = expanded) {
            AppColumn(
                fillMaxWidth = true,
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            ) {
                AppInputView(
                    value = customBodyJson,
                    onValueChange = onValueChange,
                    label = stringResource(AiImplRes.string.ai_provider_custom_body_placeholder),
                    singleLine = false,
                    maxLines = 12,
                    errorMessage = if (invalid) customBodyError((parsed as ProviderCustomBodyCodec.ParseResult.Invalid).error) else "",
                )
                val helper = when {
                    parsed is ProviderCustomBodyCodec.ParseResult.Invalid -> customBodyError(parsed.error)
                    parsed is ProviderCustomBodyCodec.ParseResult.Valid && parsed.hasThinkingKeys ->
                        stringResource(AiImplRes.string.ai_provider_custom_body_thinking_hint)
                    else -> stringResource(AiImplRes.string.ai_provider_custom_body_hint)
                }
                AppText(
                    text = helper,
                    level = AppTextLevel.CAPTION,
                    color = if (invalid) AppColors.error else AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
                val formatted = (parsed as? ProviderCustomBodyCodec.ParseResult.Valid)?.takeIf { it.entries.isNotEmpty() }
                    ?.let { ProviderCustomBodyCodec.formatJsonObject(it.entries) }
                if (formatted != null && formatted != customBodyJson.trim()) {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        AppTextButton(
                            text = stringResource(AiImplRes.string.ai_provider_custom_body_format),
                            onClick = onFormat,
                            tone = AppTextButtonTone.PRIMARY,
                            modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 自定义请求体编辑区浅色预览。
 */
@ComponentPreview
@Composable
private fun ProviderCustomBodySectionPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            ProviderCustomBodySection(
                customBodyJson = """{"temperature": 0.7, "top_p": 0.9}""",
                expanded = true,
                onExpandedChange = {},
                onValueChange = {},
                onFormat = {},
            )
        }
    }
}

/**
 * 自定义请求体编辑区深色预览。
 */
@ComponentPreviewDark
@Composable
private fun ProviderCustomBodySectionPreviewDark() {
    AppTheme(darkTheme = true) {
        AppColumn(padding = SpacePaddingLarge) {
            ProviderCustomBodySection(
                customBodyJson = """{"model": "x"}""",
                expanded = true,
                onExpandedChange = {},
                onValueChange = {},
                onFormat = {},
            )
        }
    }
}
