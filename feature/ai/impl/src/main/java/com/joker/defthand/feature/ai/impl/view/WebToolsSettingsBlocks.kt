package com.joker.defthand.feature.ai.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.preference.AppSliderPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import kotlin.math.roundToInt

/**
 * 网页工具设置页的抓取参数分组。
 *
 * 直接展示抓取超时与单次正文上限两个滑块；两者都作用于网页读取与内置搜索，
 * 所有改动只在调用方保存后写入存储。
 *
 * @param settings 编辑中的网页工具设置
 * @param enabled 是否允许编辑
 * @param onFetchTimeoutChange 抓取超时变化回调
 * @param onFetchMaxCharsChange 正文上限变化回调
 * @author Joker.X
 */
@Composable
internal fun WebToolsAdvancedBlock(
    settings: AiWebToolSettings,
    enabled: Boolean = true,
    onFetchTimeoutChange: (Int) -> Unit,
    onFetchMaxCharsChange: (Int) -> Unit,
) {
    AppFormGroup {
        item(key = "web-tools-fetch-timeout") {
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
                enabled = enabled,
                valueText = stringResource(
                    AiImplRes.string.ai_web_tools_timeout_value,
                    settings.fetchTimeoutSeconds,
                ),
                valueRange = AiWebToolSettings.MIN_FETCH_TIMEOUT_SECONDS.toFloat()..
                    AiWebToolSettings.MAX_FETCH_TIMEOUT_SECONDS.toFloat(),
                steps = TIMEOUT_SLIDER_STEPS,
            )
        }
        item(key = "web-tools-fetch-max-chars") {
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
                enabled = enabled,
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
