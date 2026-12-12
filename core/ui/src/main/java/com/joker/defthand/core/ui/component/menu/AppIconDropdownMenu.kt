package com.joker.defthand.core.ui.component.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.menu.OverlayIconDropdownMenu
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 图标按钮下拉菜单。
 *
 * 基于 COUI [OverlayIconDropdownMenu]：按钮尺寸、圆角、按压反馈、弹出层定位、弹出层宽度
 * （168–256dp，随内容取最宽行）与材质模糊全部沿用 COUI 默认值，封装层不叠加底色或额外宽度约束。
 * 只收敛分组模型与默认的选中后折叠行为，调用方按动作菜单或单选/多选菜单组合 [AppDropdownGroup]。
 *
 * 依赖 COUI `Scaffold` 提供的 `COUIPopupHost`，必须放在页面脚手架内使用。
 *
 * @param group 单个下拉分组
 * @param modifier 修饰符
 * @param enabled 图标按钮是否可交互，分组为空时由 COUI 隐式禁用
 * @param collapseOnSelection 每次选中后是否关闭弹出层
 * @param maxHeight 弹出层最大高度，为空时由 COUI 按可用空间计算
 * @param onExpandedChange 展开状态变化回调
 * @param content 图标按钮内容
 * @author Joker.X
 */
@Composable
fun AppIconDropdownMenu(
    group: AppDropdownGroup,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    collapseOnSelection: Boolean = true,
    maxHeight: Dp? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AppIconDropdownMenu(
        groups = listOf(group),
        modifier = modifier,
        enabled = enabled,
        collapseOnSelection = collapseOnSelection,
        maxHeight = maxHeight,
        onExpandedChange = onExpandedChange,
        content = content,
    )
}

/**
 * 图标按钮多分组下拉菜单。
 *
 * @param groups 由分隔线隔开的下拉分组
 * @param modifier 修饰符
 * @param enabled 图标按钮是否可交互，分组为空时由 COUI 隐式禁用
 * @param collapseOnSelection 每次选中后是否关闭弹出层，默认与 COUI 一致：单分组关闭、多分组保持展开
 * @param maxHeight 弹出层最大高度，为空时由 COUI 按可用空间计算
 * @param onExpandedChange 展开状态变化回调
 * @param content 图标按钮内容
 * @author Joker.X
 */
@Composable
fun AppIconDropdownMenu(
    groups: List<AppDropdownGroup>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    collapseOnSelection: Boolean = groups.size <= 1,
    maxHeight: Dp? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    OverlayIconDropdownMenu(
        entries = groups.map { it.toCouiEntry() },
        modifier = modifier,
        enabled = enabled,
        maxHeight = maxHeight,
        collapseOnSelection = collapseOnSelection,
        onExpandedChange = onExpandedChange,
        content = content,
    )
}

/**
 * 图标按钮下拉菜单浅色 + 深色预览。
 *
 * 弹出层依赖 `Scaffold` 提供宿主，预览外层包一层 COUI `Scaffold`；菜单在点击图标后展开，
 * 预览展示按钮的静息形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppIconDropdownMenuPreview() {
    AppTheme {
        Scaffold {
            AppColumn(
                padding = SpacePaddingLarge,
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
            ) {
                AppIconDropdownMenu(
                    group = AppDropdownGroup(
                        items = listOf(
                            AppDropdownItem(text = "按名称排序", selected = true),
                            AppDropdownItem(text = "按使用时间排序"),
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = SpacePaddingLarge),
                ) {
                    CommonIcon(
                        painter = painterResource(CoreRes.drawable.ic_tabler_adjustments_horizontal),
                        contentDescription = "排序",
                        size = SizeIconPage,
                    )
                }
            }
        }
    }
}
