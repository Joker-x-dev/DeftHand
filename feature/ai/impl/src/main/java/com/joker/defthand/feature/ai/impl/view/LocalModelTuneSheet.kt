package com.joker.defthand.feature.ai.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroupScope
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.preference.AppWindowDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.feature.ai.api.preview.LocalModelConfigPreviewParameterProvider
import kotlin.math.roundToInt

/** Agent 长上下文建议阈值。 */
private const val AGENT_CONTEXT_HINT = 16000

/**
 * @param initial 当前生效配置
 * @param acceleratorOptions 支持的推理后端
 * @param maxTokensRange 上下文范围，空值表示只读
 * @param showSpeculative 投机解码能力
 * @param showThinkingBudget 思考能力
 * @param showAgent 工具调用能力
 * @param onConfirm 保存配置快照
 */
internal fun showLocalModelTuneSheet(
    initial: LocalModelConfig,
    acceleratorOptions: List<ModelBackend>,
    maxTokensRange: IntRange?,
    showSpeculative: Boolean,
    showThinkingBudget: Boolean,
    showAgent: Boolean,
    onConfirm: (LocalModelConfig) -> Unit,
) {
    showAppFormBottomSheet(
        title = AppBottomSheetState.resolveString(AiRes.string.ai_model_tune),
        initial = initial,
        validator = { emptyMap<Unit, Unit>() },
        onConfirm = onConfirm,
        scrollFeedback = true,
    ) { config, _, edit ->
        animatedPageItem("tuning") {
            TuneFields(config, acceleratorOptions, maxTokensRange, showSpeculative, showThinkingBudget, showAgent, edit)
        }
    }
}

/**
 * @param config 参数草稿
 * @param acceleratorOptions 可选后端
 * @param maxTokensRange 上下文范围
 * @param showSpeculative 是否展示投机解码
 * @param showThinkingBudget 是否展示思考预算
 * @param showAgent 是否展示工具上下文建议
 * @param edit 更新参数
 */
@Composable
private fun TuneFields(
    config: LocalModelConfig,
    acceleratorOptions: List<ModelBackend>,
    maxTokensRange: IntRange?,
    showSpeculative: Boolean,
    showThinkingBudget: Boolean,
    showAgent: Boolean,
    edit: (LocalModelConfig) -> Unit,
) {
    val backendItems = acceleratorOptions.map { backend ->
        stringResource(
            when (backend) {
                ModelBackend.GPU -> AiRes.string.ai_tune_backend_gpu
                ModelBackend.CPU -> AiRes.string.ai_tune_backend_cpu
            }
        )
    }
    val backendIndex = acceleratorOptions.indexOf(config.backend).coerceAtLeast(0)

    AppFormGroup {
        item {
            AppWindowDropdownPreference(
                title = stringResource(AiRes.string.ai_tune_backend),
                summary = stringResource(AiRes.string.ai_tune_backend_summary),
                items = backendItems,
                selectedIndex = backendIndex,
                onSelectedIndexChange = { edit(config.copy(backend = acceleratorOptions[it])) },
            )
        }
        animatedFormItem(key = "thinking", expanded = showThinkingBudget) {
            AppSliderPreference(
                title = stringResource(AiRes.string.ai_tune_thinking_budget),
                summary = stringResource(AiRes.string.ai_tune_thinking_budget_summary),
                value = config.thinkingBudget.toFloat(),
                valueRange = 512f..8192f,
                steps = 0,
                valueText = config.thinkingBudget.toString(),
                onValueChange = { edit(config.copy(thinkingBudget = it.roundToInt().coerceAtLeast(1))) },
            )
        }
        inferenceFields(config, maxTokensRange, showAgent, edit)
        animatedFormItem(key = "speculative", expanded = showSpeculative) {
            AppSwitchPreference(
                title = stringResource(AiRes.string.ai_import_speculative),
                summary = stringResource(AiRes.string.ai_import_speculative_summary),
                checked = config.enableSpeculativeDecoding,
                onCheckedChange = { edit(config.copy(enableSpeculativeDecoding = it)) },
            )
        }
    }
}

/**
 * 导入与调参共用推理参数行。
 * @param config 参数草稿
 * @param maxTokensRange 上下文范围
 * @param showAgent 是否展示工具上下文建议
 * @param edit 更新配置
 */
internal fun AppListGroupScope.inferenceFields(
    config: LocalModelConfig,
    maxTokensRange: IntRange?,
    showAgent: Boolean,
    edit: (LocalModelConfig) -> Unit,
) {
    if (maxTokensRange != null) {
        item {
            AppSliderPreference(
                title = stringResource(AiRes.string.ai_tune_max_tokens),
                summary = if (showAgent && config.maxNumTokens < AGENT_CONTEXT_HINT) {
                    stringResource(AiRes.string.ai_tune_max_tokens_agent_hint)
                } else {
                    stringResource(AiRes.string.ai_tune_max_tokens_summary)
                },
                value = config.maxNumTokens.toFloat(),
                valueRange = maxTokensRange.first.toFloat()..maxTokensRange.last.toFloat(),
                // 与 Gallery 一致：连续滑块，取值取整。
                steps = 0,
                valueText = config.maxNumTokens.toString(),
                onValueChange = { edit(config.copy(maxNumTokens = it.roundToInt())) },
            )
        }
    } else {
        item {
            // 模型未声明上下文长度：只读展示，不可调（对齐 Gallery 的 Label 配置）。
            AppBasicComponent(
                title = stringResource(AiRes.string.ai_tune_max_tokens),
                summary = stringResource(AiRes.string.ai_tune_max_tokens_summary),
                endActions = {
                    AppText(
                        text = config.maxNumTokens.toString(),
                        level = AppTextLevel.SECONDARY,
                        color = AppColors.onSurfaceVariantSummary,
                    )
                },
            )
        }
    }
    item {
        AppSliderPreference(
            title = stringResource(AiRes.string.ai_tune_top_k),
            summary = stringResource(AiRes.string.ai_tune_top_k_summary),
            value = config.topK.toFloat(),
            valueRange = LocalModelConfig.TOP_K_RANGE.first.toFloat()..
                LocalModelConfig.TOP_K_RANGE.last.toFloat(),
            // 档位远超十档：保持连续滑杆，不绘制关键点，取值取整。
            steps = 0,
            valueText = config.topK.toString(),
            onValueChange = { edit(config.copy(topK = it.roundToInt())) },
        )
    }
    item {
        AppSliderPreference(
            title = stringResource(AiRes.string.ai_tune_top_p),
            summary = stringResource(AiRes.string.ai_tune_top_p_summary),
            value = config.topP,
            valueRange = 0f..1f,
            valueText = "%.2f".format(config.topP),
            onValueChange = { edit(config.copy(topP = it)) },
        )
    }
    item {
        AppSliderPreference(
            title = stringResource(AiRes.string.ai_tune_temperature),
            summary = stringResource(AiRes.string.ai_tune_temperature_summary),
            value = config.temperature,
            valueRange = 0f..2f,
            valueText = "%.1f".format(config.temperature),
            onValueChange = { edit(config.copy(temperature = it)) },
        )
    }
}

/** 模型调参预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun LocalModelTuneSheetPreview(
    @PreviewParameter(LocalModelConfigPreviewParameterProvider::class) config: LocalModelConfig,
) {
    AppTheme {
        AppFormBottomSheet(scrollFeedback = true) {
            animatedPageItem("tuning") {
                TuneFields(config, ModelBackend.entries, LocalModelConfig.MAX_TOKENS_RANGE, true, true, true) {}
            }
        }
    }
}
