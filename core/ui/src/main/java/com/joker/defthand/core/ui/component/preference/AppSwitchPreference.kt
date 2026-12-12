package com.joker.defthand.core.ui.component.preference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponentDefaults
import com.joker.defthand.core.ui.component.list.withColor
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.BasicComponentDefaults
import io.github.suqi8.coui.kmp.basic.Switch
import io.github.suqi8.coui.kmp.preference.SwitchPreference
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 应用统一开关设置项。
 *
 * 行容器、点击反馈、开关手势与按压联动全部由 COUI [SwitchPreference] 负责：点按或拖动开关时
 * 整行同步绘制按压蒙层。封装层不替换开关配色、不叠加底色。标题与摘要字号沿用 COUI 的
 * headlineXS 与 bodyS（令牌 headline1 / footnote1），与列表行一致。
 *
 * @param title 设置项标题
 * @param checked 开关选中状态
 * @param onCheckedChange 开关状态变化回调
 * @param modifier 修饰符
 * @param summary 设置项摘要，为空时不展示
 * @param enabled 是否可交互，默认可用；禁用时整行与开关一起置灰
 * @param titleColor 标题颜色覆盖，为空时使用 [BasicComponentDefaults.titleColor]
 * @param summaryColor 摘要颜色覆盖，为空时使用 [BasicComponentDefaults.summaryColor]
 * @param startAction 行首内容，通常为图标
 * @param endActions 开关之前的行尾内容槽
 * @param bottomAction 行底部追加内容
 * @param insideMargin 行内边距，默认与列表行同源
 * @param holdDownState 是否处于按下状态
 * @author Joker.X
 */
@Composable
fun AppSwitchPreference(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    titleColor: Color? = null,
    summaryColor: Color? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable RowScope.() -> Unit = {},
    bottomAction: (@Composable () -> Unit)? = null,
    insideMargin: PaddingValues = AppBasicComponentDefaults.InsideMargin,
    holdDownState: Boolean = false,
) {
    SwitchPreference(
        checked = checked,
        onCheckedChange = onCheckedChange,
        title = title,
        modifier = modifier,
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
 * 开关设置项浅色 + 深色预览。
 *
 * 同一份内容覆盖开关打开、关闭与禁用三种状态，以及尾部文字与行首图标。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppSwitchPreferencePreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppSwitchPreference(
                    title = "已开启",
                    summary = "点击整行或开关均可切换",
                    checked = true,
                    onCheckedChange = {},
                )
                AppSwitchPreference(
                    title = "已关闭",
                    summary = "开关处于关闭状态",
                    checked = false,
                    onCheckedChange = {},
                )
                AppSwitchPreference(
                    title = "禁用",
                    summary = "当前不可切换",
                    checked = true,
                    onCheckedChange = {},
                    enabled = false,
                )
                AppSwitchPreference(
                    title = "位置服务",
                    summary = "允许应用获取位置信息",
                    checked = true,
                    onCheckedChange = {},
                    startAction = {
                        CommonIcon(
                            painter = painterResource(CoreRes.drawable.ic_tabler_share),
                            contentDescription = null,
                            size = SizeIconPage,
                        )
                    },
                    endActions = {
                        AppText(text = "已开启", level = AppTextLevel.CAPTION)
                    },
                )
                AppSwitchPreference(
                    title = "服务通道",
                    checked = false,
                    onCheckedChange = {},
                    endActions = {
                        Switch(checked = false, onCheckedChange = {})
                    },
                )
            }
        }
    }
}
