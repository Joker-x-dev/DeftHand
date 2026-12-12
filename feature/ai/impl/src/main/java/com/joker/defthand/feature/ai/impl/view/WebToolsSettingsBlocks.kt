package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.AiWebToolSettingsNotice
import kotlin.math.roundToInt

/**
 * 网页工具设置页的高级参数分组。
 *
 * 默认折叠，展开后提供抓取超时与单次正文上限两个滑块；两者都直接作用于网页读取与内置搜索，
 * 所有改动只在调用方保存后写入存储。
 *
 * @param settings 编辑中的网页工具设置
 * @param onFetchTimeoutChange 抓取超时变化回调
 * @param onFetchMaxCharsChange 正文上限变化回调
 * @author Joker.X
 */
@Composable
internal fun WebToolsAdvancedBlock(
    settings: AiWebToolSettings,
    onFetchTimeoutChange: (Int) -> Unit,
    onFetchMaxCharsChange: (Int) -> Unit,
) {
    // 高级参数默认折叠，避免把超时与正文上限平铺在首屏。
    var expanded by rememberSaveable { mutableStateOf(false) }
    AppCard {
        AppListGroup {
            item(key = "web-tools-advanced-header") {
                AppExpandableGroupHeader(
                    title = stringResource(AiImplRes.string.ai_web_tools_section_advanced),
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    // 与设置行尾部图标保持同一语义色
                    arrowColor = AppColors.onSurfaceVariantActions,
                )
            }
            // 两个滑块行常驻声明，展开分组承担出现与收起动画，收起时不绘制行间分隔线。
            item(key = "web-tools-fetch-timeout", showDivider = expanded) {
                AppExpandableGroupContent(expanded = expanded) {
                    AppSliderPreference(
                        value = settings.fetchTimeoutSeconds.toFloat(),
                        onValueChange = { value ->
                            onFetchTimeoutChange(
                                value.roundToInt()
                                    .div(TIMEOUT_STEP_SECONDS)
                                    .times(TIMEOUT_STEP_SECONDS)
                                    .coerceIn(
                                        AiWebToolSettings.MIN_FETCH_TIMEOUT_SECONDS,
                                        AiWebToolSettings.MAX_FETCH_TIMEOUT_SECONDS,
                                    ),
                            )
                        },
                        title = stringResource(AiImplRes.string.ai_web_tools_timeout),
                        startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_clock) },
                        summary = stringResource(AiImplRes.string.ai_web_tools_timeout_summary),
                        valueText = stringResource(
                            AiImplRes.string.ai_web_tools_timeout_value,
                            settings.fetchTimeoutSeconds,
                        ),
                        valueRange = AiWebToolSettings.MIN_FETCH_TIMEOUT_SECONDS.toFloat()..
                            AiWebToolSettings.MAX_FETCH_TIMEOUT_SECONDS.toFloat(),
                        steps = TIMEOUT_SLIDER_STEPS,
                    )
                }
            }
            item(key = "web-tools-fetch-max-chars", showDivider = expanded) {
                AppExpandableGroupContent(expanded = expanded) {
                    AppSliderPreference(
                        value = settings.fetchMaxChars.toFloat(),
                        onValueChange = { value ->
                            onFetchMaxCharsChange(
                                value.roundToInt()
                                    .div(MAX_CHARS_STEP)
                                    .times(MAX_CHARS_STEP)
                                    .coerceIn(
                                        AiWebToolSettings.MIN_FETCH_MAX_CHARS,
                                        AiWebToolSettings.MAX_FETCH_MAX_CHARS,
                                    ),
                            )
                        },
                        title = stringResource(AiImplRes.string.ai_web_tools_max_chars),
                        startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_typography) },
                        summary = stringResource(AiImplRes.string.ai_web_tools_max_chars_summary),
                        valueText = stringResource(
                            AiImplRes.string.ai_web_tools_max_chars_value,
                            settings.fetchMaxChars,
                        ),
                        valueRange = AiWebToolSettings.MIN_FETCH_MAX_CHARS.toFloat()..
                            AiWebToolSettings.MAX_FETCH_MAX_CHARS.toFloat(),
                        steps = MAX_CHARS_SLIDER_STEPS,
                    )
                }
            }
        }
    }
}

/**
 * 保存区块。
 *
 * 主按钮提交当前选择，按钮下方显示未保存标记或最近一次保存结果。
 *
 * @param dirty 是否存在未保存修改
 * @param saving 是否正在保存
 * @param notice 最近一次保存结果提示
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
internal fun WebToolsSaveBlock(
    dirty: Boolean,
    saving: Boolean,
    notice: AiWebToolSettingsNotice?,
    onSave: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = SpaceVerticalSmall),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppTextButton(
            text = stringResource(
                if (saving) AiImplRes.string.ai_web_tools_saving else AiImplRes.string.ai_web_tools_save,
            ),
            onClick = onSave,
            enabled = !saving,
            tone = AppTextButtonTone.PRIMARY,
            modifier = Modifier.fillMaxWidth(),
        )
        val message = notice?.text ?: if (dirty) stringResource(AiImplRes.string.ai_web_tools_unsaved) else null
        if (message != null) {
            AppText(
                text = message,
                level = AppTextLevel.LABEL,
                color = when {
                    notice?.isError == true -> AppColors.error
                    notice != null -> AppColors.success
                    else -> AppColors.onSurfaceVariantSummary
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = SpaceVerticalSmall),
            )
        }
    }
}

/** 超时滑块的步进秒数。 */
private const val TIMEOUT_STEP_SECONDS = 5

/** 超时滑块的中间停靠点数量。 */
private const val TIMEOUT_SLIDER_STEPS =
    (AiWebToolSettings.MAX_FETCH_TIMEOUT_SECONDS - AiWebToolSettings.MIN_FETCH_TIMEOUT_SECONDS) /
        TIMEOUT_STEP_SECONDS - 1

/** 正文上限滑块的步进字符数。 */
private const val MAX_CHARS_STEP = 2_000

/** 正文上限滑块的中间停靠点数量。 */
private const val MAX_CHARS_SLIDER_STEPS =
    (AiWebToolSettings.MAX_FETCH_MAX_CHARS - AiWebToolSettings.MIN_FETCH_MAX_CHARS) / MAX_CHARS_STEP - 1
