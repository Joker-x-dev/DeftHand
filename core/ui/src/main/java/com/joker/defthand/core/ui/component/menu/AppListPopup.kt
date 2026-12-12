package com.joker.defthand.core.ui.component.menu

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import io.github.suqi8.coui.kmp.basic.DropdownGroupDivider
import io.github.suqi8.coui.kmp.basic.DropdownHeaderItem
import io.github.suqi8.coui.kmp.basic.DropdownImpl
import io.github.suqi8.coui.kmp.basic.ListPopupColumn
import io.github.suqi8.coui.kmp.basic.ListPopupDefaults
import io.github.suqi8.coui.kmp.basic.PopupPositionProvider
import io.github.suqi8.coui.kmp.overlay.OverlayListPopup

/**
 * 列表弹出层对齐方式。
 *
 * @author Joker.X
 */
enum class AppPopupAlignment {
    /** 对齐锚点起始端。 */
    START,

    /** 对齐锚点结束端。 */
    END,

    /** 对齐锚点顶部起始端。 */
    TOP_START,

    /** 对齐锚点顶部结束端。 */
    TOP_END,

    /** 对齐锚点底部起始端。 */
    BOTTOM_START,

    /** 对齐锚点底部结束端。 */
    BOTTOM_END,
}

/**
 * 列表弹出层定位方式。
 *
 * @author Joker.X
 */
enum class AppPopupPosition {
    /** 锚点下方定位，下方空间不足时翻到上方。 */
    DROPDOWN,

    /** 锚定到锚点的某个角，配合 [AppPopupAlignment] 的角落对齐使用。 */
    CONTEXT_MENU,
}

/**
 * 列表弹出层。
 *
 * 基于 COUI [OverlayListPopup]：行高、行内边距、整列共享的按压遮罩、拖动选择、禁用行处理、
 * 弹出宽度（168–256dp，随内容取最宽行）、弹出定位与材质模糊全部沿用 COUI 默认值，
 * 封装层只收敛分组模型与对齐枚举，不叠加底色或额外宽度约束。
 *
 * 条目点击只回调 [AppDropdownItem.onClick]，是否收起由调用方在回调内修改 `show` 决定，
 * 与原有菜单的收起顺序保持一致。
 *
 * 依赖 COUI `Scaffold` 提供的 `COUIPopupHost`，必须放在页面脚手架内使用。
 *
 * @param show 是否显示弹出层
 * @param onDismissRequest 点击外部或返回键时的关闭回调
 * @param groups 由分组分隔线隔开的条目分组
 * @param modifier 弹出层修饰符
 * @param alignment 相对锚点的对齐方式
 * @param position 定位方式
 * @param enableWindowDim 是否在弹出时压暗背景，COUI 菜单默认不压暗
 * @param maxHeight 弹出层最大高度，为空时只显示完整行并按可用空间计算
 * @param minWidth 弹出层最小宽度，默认跟随 COUI [ListPopupDefaults.MinWidth]
 * @param onDismissFinished 关闭动画完成回调
 * @param renderInRootScaffold 是否在根 Scaffold 中渲染，为 true 时覆盖全屏
 * @author Joker.X
 */
@Composable
fun AppListPopup(
    show: Boolean,
    onDismissRequest: () -> Unit,
    groups: List<AppDropdownGroup>,
    modifier: Modifier = Modifier,
    alignment: AppPopupAlignment = AppPopupAlignment.START,
    position: AppPopupPosition = AppPopupPosition.DROPDOWN,
    enableWindowDim: Boolean = false,
    maxHeight: Dp? = null,
    minWidth: Dp = ListPopupDefaults.MinWidth,
    onDismissFinished: (() -> Unit)? = null,
    renderInRootScaffold: Boolean = true,
) {
    OverlayListPopup(
        show = show,
        popupModifier = modifier,
        popupPositionProvider = position.couiProvider(),
        alignment = alignment.couiAlignment(),
        enableWindowDim = enableWindowDim,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        maxHeight = maxHeight,
        minWidth = minWidth,
        renderInRootScaffold = renderInRootScaffold,
    ) {
        ListPopupColumn {
            groups.forEachIndexed { groupIndex, group ->
                if (groupIndex > 0) {
                    // 分组之间使用 COUI 标准分组分隔，与下拉菜单的分组表现一致。
                    DropdownGroupDivider()
                }
                group.title?.let { title -> DropdownHeaderItem(text = title) }
                group.items.forEachIndexed { index, item ->
                    DropdownImpl(
                        item = item.toCouiItem(),
                        optionSize = group.items.size,
                        isSelected = item.selected,
                        index = index,
                        enabled = group.enabled && item.enabled,
                        onSelectedIndexChange = { item.onClick?.invoke() },
                    )
                }
            }
        }
    }
}

/**
 * 把项目侧定位方式映射为 COUI 定位器。
 *
 * @return COUI 弹出层定位器
 * @author Joker.X
 */
private fun AppPopupPosition.couiProvider(): PopupPositionProvider = when (this) {
    AppPopupPosition.DROPDOWN -> ListPopupDefaults.DropdownPositionProvider
    AppPopupPosition.CONTEXT_MENU -> ListPopupDefaults.ContextMenuPositionProvider
}

/**
 * 把项目侧对齐方式映射为 COUI 对齐枚举。
 *
 * @return COUI 弹出层对齐方式
 * @author Joker.X
 */
private fun AppPopupAlignment.couiAlignment(): PopupPositionProvider.Align = when (this) {
    AppPopupAlignment.START -> PopupPositionProvider.Align.Start
    AppPopupAlignment.END -> PopupPositionProvider.Align.End
    AppPopupAlignment.TOP_START -> PopupPositionProvider.Align.TopStart
    AppPopupAlignment.TOP_END -> PopupPositionProvider.Align.TopEnd
    AppPopupAlignment.BOTTOM_START -> PopupPositionProvider.Align.BottomStart
    AppPopupAlignment.BOTTOM_END -> PopupPositionProvider.Align.BottomEnd
}
