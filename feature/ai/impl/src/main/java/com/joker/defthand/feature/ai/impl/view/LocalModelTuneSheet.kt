package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.feature.ai.api.preview.LocalModelConfigPreviewParameterProvider
import com.joker.defthand.feature.ai.impl.viewmodel.LocalModelTuneSheetViewModel
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.impl.markdown.text

/** Agent 工具对上下文的建议下限。 */
private const val AGENT_CONTEXT_HINT = 16000

/**
 * 端侧模型性能调节弹层路由入口。
 *
 * 弹层由 [LocalModelTuneSheetViewModel] 打开并传入自身，路由收集推理属性后交给 Screen / Content 渲染。
 *
 * @param viewModel 性能调节弹层 ViewModel
 * @author Joker.X
 */
@Composable
fun LocalModelTuneSheetRoute(
    viewModel: LocalModelTuneSheetViewModel,
) {
    // 正在编辑的推理属性。
    val config by viewModel.config.collectAsState()
    // 可选加速器。
    val acceleratorOptions by viewModel.acceleratorOptions.collectAsState()
    // 记忆长度可调范围（null 表示只读）。
    val maxTokensRange by viewModel.maxTokensRange.collectAsState()
    // 是否显示投机解码开关。
    val showSpeculative by viewModel.showSpeculative.collectAsState()
    // 是否显示识别模式选择。
    // 是否显示思考预算。
    val showThinkingBudget by viewModel.showThinkingBudget.collectAsState()
    // 模型是否声明 Agent 能力。
    val showAgent by viewModel.showAgent.collectAsState()

    LocalModelTuneSheetScreen(
        config = config,
        acceleratorOptions = acceleratorOptions,
        maxTokensRange = maxTokensRange,
        showSpeculative = showSpeculative,
        showThinkingBudget = showThinkingBudget,
        showAgent = showAgent,
        onBackendChange = viewModel::onBackendChange,
        onMaxTokensChange = viewModel::onMaxTokensChange,
        onTopKChange = viewModel::onTopKChange,
        onTopPChange = viewModel::onTopPChange,
        onTemperatureChange = viewModel::onTemperatureChange,
        onSpeculativeChange = viewModel::onSpeculativeChange,
        onThinkingBudgetChange = viewModel::onThinkingBudgetChange,
    )
}

/**
 * 端侧模型性能调节弹层骨架。
 *
 * 对齐 Google AI Edge Gallery：记忆长度仅在已知上下文长度时可调，投机解码仅在模型支持时显示。
 *
 * @param config 推理属性
 * @param acceleratorOptions 可选加速器
 * @param maxTokensRange 记忆长度可调范围，null 表示只读
 * @param showSpeculative 是否显示投机解码开关
 * @param onBackendChange 后端切换回调
 * @param onMaxTokensChange 上下文长度变化回调
 * @param onTopKChange Top-K 变化回调
 * @param onTopPChange Top-P 变化回调
 * @param onTemperatureChange 温度变化回调
 * @param onSpeculativeChange 投机解码变化回调
 * @author Joker.X
 */
@Composable
fun LocalModelTuneSheetScreen(
    config: LocalModelConfig = LocalModelConfig(),
    acceleratorOptions: List<ModelBackend> = listOf(ModelBackend.GPU, ModelBackend.CPU),
    maxTokensRange: IntRange? = LocalModelConfig.MAX_TOKENS_RANGE,
    showSpeculative: Boolean = false,
    showThinkingBudget: Boolean = false,
    showAgent: Boolean = false,
    onBackendChange: (Int) -> Unit = {},
    onMaxTokensChange: (Float) -> Unit = {},
    onTopKChange: (Float) -> Unit = {},
    onTopPChange: (Float) -> Unit = {},
    onTemperatureChange: (Float) -> Unit = {},
    onSpeculativeChange: (Boolean) -> Unit = {},
    onThinkingBudgetChange: (Float) -> Unit = {},
) {
    val settings = LocalAppSettings.current
    // 推理后端选项文案。
    val backendItems = acceleratorOptions.map { backend ->
        stringResource(
            when (backend) {
                ModelBackend.GPU -> AiRes.string.ai_tune_backend_gpu
                ModelBackend.CPU -> AiRes.string.ai_tune_backend_cpu
            }
        )
    }
    val backendIndex = acceleratorOptions.indexOf(config.backend).coerceAtLeast(0)

    // 列表按内容高度自适应，短表单不撑满弹层。
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (settings.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
    ) {
        item {
            // 推理属性分组：弹层内的设置行统一收进分组卡片，行间分隔线由 COUI 列表分组绘制。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        WindowDropdownPreference(
                            title = stringResource(AiRes.string.ai_tune_backend),
                            summary = stringResource(AiRes.string.ai_tune_backend_summary),
                            items = backendItems,
                            selectedIndex = backendIndex,
                            onSelectedIndexChange = onBackendChange,
                        )
                    }
                    if (showThinkingBudget) {
                        item {
                            // 思考预算属于模型运行参数；思考开关统一由 AI 设置页控制。
                            SliderPreference(
                                title = stringResource(AiRes.string.ai_tune_thinking_budget),
                                summary = stringResource(AiRes.string.ai_tune_thinking_budget_summary),
                                value = config.thinkingBudget.toFloat(),
                                valueRange = 512f..8192f,
                                steps = 0,
                                valueText = config.thinkingBudget.toString(),
                                onValueChange = onThinkingBudgetChange,
                            )
                        }
                    }
                    if (maxTokensRange != null) {
                        item {
                            SliderPreference(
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
                                onValueChange = onMaxTokensChange,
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
                        SliderPreference(
                            title = stringResource(AiRes.string.ai_tune_top_k),
                            summary = stringResource(AiRes.string.ai_tune_top_k_summary),
                            value = config.topK.toFloat(),
                            valueRange = LocalModelConfig.TOP_K_RANGE.first.toFloat()..
                                LocalModelConfig.TOP_K_RANGE.last.toFloat(),
                            // 档位远超十档：保持连续滑杆，不绘制关键点，取值取整。
                            steps = 0,
                            valueText = config.topK.toString(),
                            onValueChange = onTopKChange,
                        )
                    }
                    item {
                        SliderPreference(
                            title = stringResource(AiRes.string.ai_tune_top_p),
                            summary = stringResource(AiRes.string.ai_tune_top_p_summary),
                            value = config.topP,
                            valueRange = 0f..1f,
                            valueText = "%.2f".format(config.topP),
                            onValueChange = onTopPChange,
                        )
                    }
                    item {
                        SliderPreference(
                            title = stringResource(AiRes.string.ai_tune_temperature),
                            summary = stringResource(AiRes.string.ai_tune_temperature_summary),
                            value = config.temperature,
                            valueRange = 0f..2f,
                            valueText = "%.1f".format(config.temperature),
                            onValueChange = onTemperatureChange,
                        )
                    }
                    if (showSpeculative) {
                        item {
                            // 模型支持投机解码时，提供运行时开关。
                            AppSwitchPreference(
                                title = stringResource(AiRes.string.ai_import_speculative),
                                summary = stringResource(AiRes.string.ai_import_speculative_summary),
                                checked = config.enableSpeculativeDecoding,
                                onCheckedChange = onSpeculativeChange,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 端侧模型性能调节弹层浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun LocalModelTuneSheetPreview(
    // 配置注入已调整与默认两组输入，并展开投机解码与识别方式两个高级区块。
    @PreviewParameter(LocalModelConfigPreviewParameterProvider::class) config: LocalModelConfig,
) {
    AppTheme {
        LocalModelTuneSheetScreen(
            config = config,
            showSpeculative = true,
        )
    }
}
