package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import io.github.suqi8.coui.kmp.basic.Stepper
import io.github.suqi8.coui.kmp.basic.StepperDefaults
import io.github.suqi8.coui.kmp.preference.StepperPreference

/**
 * 应用统一数值步进设置项。
 *
 * 行布局、减号 / 加号按钮、长按连续步进、边界禁用与步进震动全部由 COUI [StepperPreference]
 * 负责；封装层不替换步进器配色、不叠加底色。行内边距默认与列表行同源（16dp × 10dp），
 * 步进器按 COUI 规则伸入行的垂直内边距，行高与普通设置项一致。
 *
 * @param value 当前数值
 * @param onValueChange 步进后的数值回调，取值已钳制在 [minValue]..[maxValue]
 * @param title 设置项标题
 * @param modifier 修饰符
 * @param summary 设置项摘要，为空时不展示
 * @param minValue 可达到的最小值，默认与 COUI 一致
 * @param maxValue 可达到的最大值，默认与 COUI 一致
 * @param step 每次步进的增量，默认与 COUI 一致
 * @param enabled 整行与步进器是否可用
 * @param onValueClick 可选的数字编辑入口，仅响应中间数字区域
 * @param insideMargin 行内边距，默认 [AppBasicComponentDefaults.InsideMargin]
 * @author Joker.X
 */
@Composable
fun AppStepperPreference(
    value: Int,
    onValueChange: (Int) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    minValue: Int = StepperDefaults.MinValue,
    maxValue: Int = StepperDefaults.MaxValue,
    step: Int = 1,
    enabled: Boolean = true,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    onValueClick: (() -> Unit)? = null,
) {
    if (onValueClick != null) {
        AppBasicComponent(
            title = title,
            summary = summary,
            modifier = modifier,
            enabled = enabled,
            insideMargin = insideMargin,
            endActions = {
                Box(contentAlignment = Alignment.Center) {
                    Stepper(
                        value = value, onValueChange = onValueChange, minValue = minValue,
                        maxValue = maxValue, step = step, enabled = enabled,
                    )
                    // 中间数值无点击槽，触控区限于 COUI 指示器宽度，避开两侧连续步进按键。
                    Box(
                        Modifier.size(StepperDefaults.IndicatorMinWidth, StepperDefaults.ButtonSize)
                            .clickable(enabled = enabled, onClickLabel = title, onClick = onValueClick),
                    )
                }
            },
        )
        return
    }
    StepperPreference(
        value = value,
        onValueChange = onValueChange,
        title = title,
        modifier = modifier,
        summary = summary,
        minValue = minValue,
        maxValue = maxValue,
        step = step,
        enabled = enabled,
        insideMargin = insideMargin,
    )
}

/**
 * 数值步进设置项浅色 + 深色预览。
 *
 * 覆盖普通步进、带摘要与禁用三种形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppStepperPreferencePreview() {
    var duration by remember { mutableIntStateOf(300) }
    var count by remember { mutableIntStateOf(2) }
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppStepperPreference(
                    value = duration,
                    onValueChange = { duration = it },
                    title = "滑动时长",
                    minValue = 0,
                )
                AppStepperPreference(
                    value = count,
                    onValueChange = { count = it },
                    title = "最大执行次数",
                    summary = "留空表示跟随规则组",
                    minValue = 0,
                )
                AppStepperPreference(
                    value = 5,
                    onValueChange = {},
                    title = "禁用",
                    enabled = false,
                )
            }
        }
    }
}
