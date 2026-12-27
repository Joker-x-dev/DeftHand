package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.card.containerNavigationOrNull
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import com.joker.defthand.core.ui.component.list.withColor
import io.github.suqi8.coui.kmp.basic.BasicComponentDefaults
import io.github.suqi8.coui.kmp.preference.SwitchWithDividerPreference

/**
 * 左侧可点击、右侧为开关的设置项。
 *
 * 行左侧是完整的 [BasicComponent] 点击区，右侧是独立开关，两者之间由 COUI [SwitchWithDividerPreference]
 * 绘制竖分隔线与各自的按压反馈：点左侧进入详情，点开关只切换状态，互不触发。封装层不替换配色、
 * 不叠加底色或内边距。
 *
 * 左点击与右开关是两种操作时使用本组件；只有开关一种操作时用 [AppSwitchPreference]。
 *
 * @param title 设置项标题
 * @param checked 开关选中状态
 * @param onCheckedChange 开关状态变化回调
 * @param modifier 修饰符
 * @param containerTransform 正文单击进入应用内页面时，从当前容器展开
 * @param onClick 左侧点击回调，为空时左侧不可点击
 * @param summary 设置项摘要，为空时不展示
 * @param enabled 是否可交互，默认可用；禁用时左侧与开关一起置灰
 * @param titleColor 标题颜色覆盖，为空时使用 [BasicComponentDefaults.titleColor]
 * @param summaryColor 摘要颜色覆盖，为空时使用 [BasicComponentDefaults.summaryColor]
 * @param startAction 行首内容，通常为图标
 * @param endActions 竖分隔线之前、开关之前的行尾内容槽
 * @param bottomAction 行底部追加内容
 * @param insideMargin 行内边距，默认与列表行同源
 * @param holdDownState 左侧是否处于按下状态
 * @author Joker.X
 */
@Composable
fun AppSwitchWithDividerPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    summary: String? = null,
    enabled: Boolean = true,
    titleColor: Color? = null,
    summaryColor: Color? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: (@Composable RowScope.() -> Unit)? = null,
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    holdDownState: Boolean = false,
    containerTransform: Boolean = false,
) {
    val navigation = containerNavigationOrNull(containerTransform, onClick)
    SwitchWithDividerPreference(
        checked = checked,
        onCheckedChange = onCheckedChange,
        title = title,
        modifier = modifier.then(navigation?.modifier ?: Modifier),
        onClick = navigation?.onClick ?: onClick,
        titleColor = BasicComponentDefaults.titleColor().withColor(titleColor),
        summary = summary,
        summaryColor = BasicComponentDefaults.summaryColor().withColor(summaryColor),
        startAction = startAction,
        endActions = endActions,
        bottomAction = bottomAction,
        insideMargin = insideMargin,
        holdDownState = holdDownState,
        enabled = enabled,
    )
}

/**
 * 左点击 + 右开关设置项浅色 + 深色预览。
 *
 * 覆盖可点击、仅开关、禁用三种形态，核对竖分隔线与左侧按压反馈。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppSwitchWithDividerPreferencePreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppSwitchWithDividerPreference(
                    title = "自动更新",
                    summary = "点击进入更新设置",
                    checked = true,
                    onCheckedChange = {},
                    onClick = {},
                )
                AppSwitchWithDividerPreference(
                    title = "仅开关",
                    checked = false,
                    onCheckedChange = {},
                )
                AppSwitchWithDividerPreference(
                    title = "已禁用",
                    summary = "整行与开关均不可用",
                    checked = true,
                    onCheckedChange = {},
                    onClick = {},
                    enabled = false,
                )
            }
        }
    }
}
