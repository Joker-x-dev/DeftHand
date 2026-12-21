package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.feature.ai.impl.model.LocalModelImportDraft

/**
 * @param name 文件默认名称，允许留空
 * @param onConfirm 提交受控范围内的配置
 */
internal fun showLocalModelImportSheet(name: String, onConfirm: (LocalModelImportDraft) -> Unit) {
    showAppFormBottomSheet(
        title = AppBottomSheetState.resolveString(AiRes.string.ai_import_title),
        initial = LocalModelImportDraft(name),
        validator = { emptyMap<Unit, Unit>() },
        onConfirm = onConfirm,
        scrollFeedback = true,
    ) { draft, _, edit -> importFields(draft, edit) }
}

/**
 * @param draft 导入草稿
 * @param edit 更新当前弹层草稿
 */
private fun LazyListScope.importFields(draft: LocalModelImportDraft, edit: (LocalModelImportDraft) -> Unit) {
    animatedPageItem("name") {
        AppInputView(
            value = draft.name,
            onValueChange = { edit(draft.copy(name = it)) },
            title = stringResource(AiRes.string.ai_import_name),
            showClearButton = true,
        )
    }
    animatedPageItem("parameters") {
        AppFormGroup {
            inferenceFields(draft.config, LocalModelConfig.MAX_TOKENS_RANGE, false) { edit(draft.copy(config = it)) }
        }
    }
    animatedPageItem("capabilities") {
        AppFormGroup {
            item {
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_import_support_image),
                    checked = draft.supportVision,
                    onCheckedChange = { edit(draft.copy(supportVision = it)) },
                )
            }
            item {
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_import_speculative),
                    summary = stringResource(AiRes.string.ai_import_speculative_summary),
                    checked = draft.speculativeDecoding,
                    onCheckedChange = { edit(draft.copy(speculativeDecoding = it)) },
                )
            }
            item {
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_import_accelerator_gpu),
                    checked = draft.accelerators.contains(ModelBackend.GPU),
                    onCheckedChange = { edit(draft.select(ModelBackend.GPU, it)) },
                )
            }
            item {
                AppSwitchPreference(
                    title = stringResource(AiRes.string.ai_import_accelerator_cpu),
                    checked = draft.accelerators.contains(ModelBackend.CPU),
                    onCheckedChange = { edit(draft.select(ModelBackend.CPU, it)) },
                )
            }
        }
    }
}

/** 导入弹层预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun LocalModelImportSheetPreview() {
    AppTheme {
        AppFormBottomSheet(scrollFeedback = true) { importFields(LocalModelImportDraft("gemma-4-E2B-it")) {} }
    }
}
