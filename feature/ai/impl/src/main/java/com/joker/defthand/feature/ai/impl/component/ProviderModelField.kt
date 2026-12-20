package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.dialog.AppInputDialog
import com.joker.defthand.core.ui.component.form.formFieldTitle
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.menu.AppPopupPosition
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 供应商表单的模型名选择项。
 *
 * 点击行内下拉选择模型：先按接口地址拉取 `/models` 列表，命中后直接填入；
 * 列表为空或服务商不提供模型端点时使用手动输入兜底。当前值始终显示在行摘要上，
 * 便于在不展开的情况下确认正在使用的模型标识。
 *
 * @param value 当前模型标识
 * @param models 已拉取的模型标识列表
 * @param fetching 模型列表拉取中
 * @param onModelChange 模型标识变化回调
 * @param onFetchModels 拉取模型列表回调
 * @param enabled 是否允许选择、拉取或手动输入
 * @param required 保存时是否要求选择模型
 * @param modifier 修饰符
 * @author Joker.X
 */
@Composable
internal fun ProviderModelField(
    value: String,
    models: List<String>,
    fetching: Boolean,
    onModelChange: (String) -> Unit,
    onFetchModels: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    required: Boolean = true,
) {
    // 下拉是否展开。
    var expanded by remember { mutableStateOf(false) }
    // 手动输入对话框是否展开。
    var manualInput by remember { mutableStateOf(false) }
    // 手动输入框内容，打开时以当前模型标识为初值。
    var manualText by remember { mutableStateOf("") }

    val fetchLabel = stringResource(
        if (fetching) {
            AiImplRes.string.ai_provider_model_fetching
        } else {
            AiImplRes.string.ai_provider_model_fetch
        },
    )
    val manualLabel = stringResource(AiImplRes.string.ai_provider_model_manual)
    val title = stringResource(AiImplRes.string.ai_provider_model)
    val hint = stringResource(AiImplRes.string.ai_provider_model_hint)

    Box(modifier = modifier) {
        AppCard {
            AppArrowPreference(
                title = formFieldTitle(title, required),
                enabled = enabled,
                summary = value.ifBlank { hint },
                onClick = { expanded = true },
            )
        }
        // 拉取动作与候选模型分组展示；候选为空时只保留拉取与手动输入。
        val groups = buildList {
            add(
                AppDropdownGroup(
                    items = listOf(
                        AppDropdownItem(
                            text = fetchLabel,
                            enabled = enabled && !fetching,
                            onClick = onFetchModels,
                        ),
                    ),
                ),
            )
            if (models.isNotEmpty()) {
                add(
                    AppDropdownGroup(
                        items = models.map { model ->
                            AppDropdownItem(
                                text = model,
                                selected = model == value,
                                onClick = {
                                    onModelChange(model)
                                    expanded = false
                                },
                            )
                        },
                    ),
                )
            }
            add(
                AppDropdownGroup(
                    items = listOf(
                        AppDropdownItem(
                            text = manualLabel,
                            onClick = {
                                expanded = false
                                manualText = value
                                manualInput = true
                            },
                        ),
                    ),
                ),
            )
        }
        // 向上展开并右对齐锚点，避免被键盘或底部栏遮挡。
        AppListPopup(
            show = enabled && expanded,
            onDismissRequest = { expanded = false },
            groups = groups,
            position = AppPopupPosition.CONTEXT_MENU,
            alignment = AppPopupAlignment.END,
        )
    }

    AppInputDialog(
        show = enabled && manualInput,
        value = manualText,
        onValueChange = { manualText = it },
        onDismissRequest = { manualInput = false },
        title = formFieldTitle(title, required = true),
        label = hint,
        confirmEnabled = enabled && manualText.isNotBlank(),
        onConfirm = { input ->
            onModelChange(input.trim())
            manualInput = false
        },
        onCancel = { manualInput = false },
    )
}

/**
 * 模型名选择项浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun ProviderModelFieldPreview() {
    AppTheme {
        ProviderModelField(
            value = "gpt-4o",
            models = listOf("gpt-4o", "gpt-4o-mini", "o1-preview"),
            fetching = false,
            onModelChange = {},
            onFetchModels = {},
        )
    }
}
