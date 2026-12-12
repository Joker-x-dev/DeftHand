package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import io.github.suqi8.coui.kmp.preference.SliderPreference

/**
 * 应用统一滑杆设置项。
 *
 * 行布局、滑杆绘制、关键点、触感与按压反馈全部由 COUI [SliderPreference] 负责；封装层不叠加
 * 底色、内边距或颜色覆盖，行高与标题字号沿用 COUI 默认值。行内边距默认与列表行同源
 * （16dp × 10dp），替换后行高保持不变。
 *
 * 关键点默认不绘制：百分比、token 上限这类档位较多的滑杆保持连续形态，不会连成一排圆点。
 * 只有确实需要离散档位提示时才显式开启 [showKeyPoints]，档位数应 ≤ 10。
 *
 * @param value 当前取值
 * @param onValueChange 取值变化回调
 * @param modifier 修饰符
 * @param title 设置项标题
 * @param summary 设置项摘要，为空时不展示
 * @param startAction 行首内容
 * @param valueText 行尾取值文本，为空时不展示
 * @param endActions 行尾追加内容
 * @param bottomAction 滑杆上方的底部内容
 * @param onClick 整行点击回调；非空时行尾展示箭头
 * @param enabled 整行是否可交互
 * @param valueRange 取值范围
 * @param steps 离散取值档位；0 表示连续滑动
 * @param onValueChangeFinished 滑动结束回调
 * @param showKeyPoints 是否绘制关键点，默认 false 保持连续滑杆；只有确实需要离散档位提示时
 * 才开启，档位数应 ≤ 10
 * @param keyPoints 自定义关键点；为空时按 [steps] 计算
 * @param insideMargin 行内边距，默认 [AppBasicComponentDefaults.InsideMargin]
 * @author Joker.X
 */
@Composable
fun AppSliderPreference(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    valueText: String? = null,
    endActions: @Composable (RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    showKeyPoints: Boolean = false,
    keyPoints: List<Float>? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
) {
    SliderPreference(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        title = title,
        summary = summary,
        startAction = startAction,
        valueText = valueText,
        endActions = endActions,
        bottomAction = bottomAction,
        onClick = onClick,
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        showKeyPoints = showKeyPoints,
        keyPoints = keyPoints,
        insideMargin = insideMargin,
    )
}

/**
 * 滑杆设置项浅色 + 深色预览。
 *
 * 覆盖默认连续滑杆（不绘制关键点）与少量关键点的显式开启形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppSliderPreferencePreview() {
    var temperature by remember { mutableFloatStateOf(0.5f) }
    var level by remember { mutableFloatStateOf(3f) }
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 默认形态：连续滑动，不绘制关键点。
                AppSliderPreference(
                    title = "温度",
                    value = temperature,
                    onValueChange = { temperature = it },
                    valueText = "%.2f".format(temperature),
                    valueRange = 0f..1f,
                )
                // 离散形态：档位少，显式开启关键点。
                AppSliderPreference(
                    title = "档位",
                    value = level,
                    onValueChange = { level = it },
                    valueText = "第 ${level.toInt()} 档",
                    valueRange = 1f..5f,
                    steps = 3,
                    showKeyPoints = true,
                )
            }
        }
    }
}
