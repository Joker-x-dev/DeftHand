package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.feature.ai.impl.viewmodel.LocalModelImportSheetViewModel
import io.github.suqi8.coui.kmp.preference.SliderPreference
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 本地模型导入弹层路由入口。
 *
 * 弹层由 [LocalModelImportSheetViewModel] 打开并传入自身，路由收集表单状态后交给 Screen / Content 渲染。
 *
 * @param viewModel 本地模型导入弹层 ViewModel
 * @author Joker.X
 */
@Composable
fun LocalModelImportSheetRoute(
    viewModel: LocalModelImportSheetViewModel,
) {
    // 表单字段状态。
    val name by viewModel.name.collectAsState()
    val config by viewModel.config.collectAsState()
    val supportVision by viewModel.supportVision.collectAsState()
    val speculativeDecoding by viewModel.speculativeDecoding.collectAsState()
    val accelerators by viewModel.accelerators.collectAsState()

    LocalModelImportSheetScreen(
        name = name,
        config = config,
        supportVision = supportVision,
        speculativeDecoding = speculativeDecoding,
        accelerators = accelerators,
        onNameChange = viewModel::onNameChange,
        onMaxTokensChange = viewModel::onMaxTokensChange,
        onTopKChange = viewModel::onTopKChange,
        onTopPChange = viewModel::onTopPChange,
        onTemperatureChange = viewModel::onTemperatureChange,
        onSupportVisionChange = viewModel::onSupportVisionChange,
        onSpeculativeDecodingChange = viewModel::onSpeculativeDecodingChange,
        onAcceleratorChange = viewModel::onAcceleratorChange,
    )
}

/**
 * 本地模型导入弹层骨架。
 *
 * 采用 Miuix 设置风格：名称输入框 + 默认推理参数滑块 + 能力开关；参数范围与 Google AI Edge Gallery 对齐。
 *
 * @param name 展示名称
 * @param config 默认推理参数
 * @param supportVision 是否支持图片输入
 * @param speculativeDecoding 是否支持投机解码
 * @param accelerators 兼容加速器集合
 * @param onNameChange 名称变化回调
 * @param onMaxTokensChange 上下文长度变化回调
 * @param onTopKChange Top-K 变化回调
 * @param onTopPChange Top-P 变化回调
 * @param onTemperatureChange 温度变化回调
 * @param onSupportVisionChange 支持图片变化回调
 * @param onSpeculativeDecodingChange 投机解码变化回调
 * @param onAcceleratorChange 加速器切换回调
 * @author Joker.X
 */
@Composable
fun LocalModelImportSheetScreen(
    name: String = "",
    config: LocalModelConfig = LocalModelConfig(),
    supportVision: Boolean = false,
    speculativeDecoding: Boolean = false,
    accelerators: Set<ModelBackend> = setOf(ModelBackend.GPU),
    onNameChange: (String) -> Unit = {},
    onMaxTokensChange: (Float) -> Unit = {},
    onTopKChange: (Float) -> Unit = {},
    onTopPChange: (Float) -> Unit = {},
    onTemperatureChange: (Float) -> Unit = {},
    onSupportVisionChange: (Boolean) -> Unit = {},
    onSpeculativeDecodingChange: (Boolean) -> Unit = {},
    onAcceleratorChange: (ModelBackend, Boolean) -> Unit = { _, _ -> },
) {
    val settings = LocalAppSettings.current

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
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        item {
            // 展示名称输入框。
            AppInputView(
                value = name,
                onValueChange = onNameChange,
                title = stringResource(AiRes.string.ai_import_name),
                showClearButton = true,
            )
        }
        item {
            // 默认推理参数分组：弹层内的设置行统一收进分组卡片，行间分隔线由 COUI 列表分组绘制。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        SliderPreference(
                            title = stringResource(AiRes.string.ai_tune_max_tokens),
                            summary = stringResource(AiRes.string.ai_tune_max_tokens_summary),
                            value = config.maxNumTokens.toFloat(),
                            valueRange = LocalModelConfig.MAX_TOKENS_RANGE.first.toFloat()..
                                LocalModelConfig.MAX_TOKENS_RANGE.last.toFloat(),
                            // 与 Gallery 一致：连续滑块，取值取整。
                            steps = 0,
                            valueText = config.maxNumTokens.toString(),
                            onValueChange = onMaxTokensChange,
                        )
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
                }
            }
        }
        item {
            // 能力与兼容加速器同属导入时的运行配置，保持一张卡片。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiRes.string.ai_import_support_image),
                            checked = supportVision,
                            onCheckedChange = onSupportVisionChange,
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiRes.string.ai_import_speculative),
                            summary = stringResource(AiRes.string.ai_import_speculative_summary),
                            checked = speculativeDecoding,
                            onCheckedChange = onSpeculativeDecodingChange,
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiRes.string.ai_import_accelerator_gpu),
                            checked = accelerators.contains(ModelBackend.GPU),
                            onCheckedChange = { onAcceleratorChange(ModelBackend.GPU, it) },
                        )
                    }
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiRes.string.ai_import_accelerator_cpu),
                            checked = accelerators.contains(ModelBackend.CPU),
                            onCheckedChange = { onAcceleratorChange(ModelBackend.CPU, it) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 本地模型导入弹层浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun LocalModelImportSheetPreview() {
    AppTheme {
        LocalModelImportSheetScreen(name = "gemma-4-E2B-it")
    }
}
