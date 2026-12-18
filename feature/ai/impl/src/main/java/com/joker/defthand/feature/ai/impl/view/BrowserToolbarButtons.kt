package com.joker.defthand.feature.ai.impl.view

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppListPopup
import com.joker.defthand.core.ui.component.menu.AppPopupAlignment
import com.joker.defthand.core.ui.component.menu.AppPopupPosition
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 地址栏内的历史导航按钮。
 *
 * 与地址输入同处一张工具卡片，采用无材质底的图标按钮，避免与顶栏系统级圆钮混杂。
 * 禁用态使用统一的禁用文字色，保持图标可辨认且不与可用态混淆。
 *
 * @param iconRes 图标资源
 * @param description 无障碍描述
 * @param enabled 是否可点击
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
internal fun BrowserHistoryButton(
    @DrawableRes iconRes: Int,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    AppIconButton(
        painter = painterResource(iconRes),
        contentDescription = description,
        onClick = onClick,
        enabled = enabled,
        iconSize = SizeIconEntry,
        tint = if (enabled) AppColors.onSurface else AppColors.disabledOnSurface,
        material = false,
    )
}

/**
 * 刷新与停止按钮。
 *
 * 加载中显示停止图标，空闲时显示刷新图标；两个状态共用地址栏尾部位置，
 * 可用性由传入的 enabled 决定，禁用态取统一的禁用色。
 *
 * @param loading 是否正在加载
 * @param enabled 是否可点击
 * @param onClick 点击回调
 * @author Joker.X
 */
@Composable
internal fun BrowserRefreshButton(
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val description = stringResource(
        if (loading) AiImplRes.string.ai_browser_stop else AiImplRes.string.ai_browser_reload,
    )
    AppIconButton(
        painter = painterResource(
            if (loading) AiImplRes.drawable.ic_tabler_x else AiImplRes.drawable.ic_tabler_refresh,
        ),
        contentDescription = description,
        onClick = onClick,
        enabled = enabled,
        iconSize = SizeIconEntry,
        tint = if (enabled) AppColors.onSurface else AppColors.disabledOnSurface,
        material = false,
    )
}

/**
 * 地址提交按钮。
 *
 * 仅在编辑态出现，位于地址输入尾部；地址为空或动作占用期间保持禁用。
 *
 * @param canSubmit 是否允许提交
 * @param onSubmit 提交回调
 * @author Joker.X
 */
@Composable
internal fun BrowserSubmitAction(
    canSubmit: Boolean,
    onSubmit: () -> Unit,
) {
    AppIconButton(
        painter = painterResource(AiImplRes.drawable.ic_tabler_arrow_right),
        contentDescription = stringResource(AiImplRes.string.ai_browser_go),
        onClick = onSubmit,
        enabled = canSubmit,
        iconSize = SizeIconEntry,
        tint = if (canSubmit) AppColors.primary else AppColors.disabledOnSurface,
        material = false,
    )
}

/**
 * 更多操作菜单。
 *
 * 复用应用列表弹层，由根 Scaffold 的弹层宿主绘制，避免被工具卡片裁剪；
 * 菜单以触发按钮右缘为锚点向下展开，页面操作与浏览数据分为两组，清理数据使用危险色。
 *
 * @param expanded 是否展开
 * @param onExpandedChange 展开状态变化回调
 * @param openExternalEnabled 是否可在外部应用打开
 * @param closePageEnabled 是否可关闭页面
 * @param clearDataEnabled 是否可清除浏览数据
 * @param onOpenExternal 在外部应用打开回调
 * @param onClosePage 关闭页面回调
 * @param onClearData 清除浏览数据回调
 * @author Joker.X
 */
@Composable
internal fun BrowserOverflowMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    openExternalEnabled: Boolean,
    closePageEnabled: Boolean,
    clearDataEnabled: Boolean,
    onOpenExternal: () -> Unit,
    onClosePage: () -> Unit,
    onClearData: () -> Unit,
) {
    val groups = listOf(
        AppDropdownGroup(
            title = stringResource(AiImplRes.string.ai_browser_page_action),
            items = listOf(
                browserMenuItem(
                    text = stringResource(AiImplRes.string.ai_browser_open_external),
                    iconRes = AiImplRes.drawable.ic_tabler_external_link,
                    enabled = openExternalEnabled,
                    onClick = onOpenExternal,
                ),
                browserMenuItem(
                    text = stringResource(AiImplRes.string.ai_browser_close_page),
                    iconRes = AiImplRes.drawable.ic_tabler_x,
                    enabled = closePageEnabled,
                    onClick = onClosePage,
                ),
            ),
        ),
        AppDropdownGroup(
            title = stringResource(AiImplRes.string.ai_browser_data_action),
            items = listOf(
                browserMenuItem(
                    text = stringResource(AiImplRes.string.ai_browser_clear_data),
                    iconRes = CoreRes.drawable.ic_tabler_trash,
                    enabled = clearDataEnabled,
                    alert = true,
                    onClick = onClearData,
                ),
            ),
        ),
    )
    Box {
        AppIconButton(
            painter = painterResource(AiImplRes.drawable.ic_tabler_dots),
            contentDescription = stringResource(AiImplRes.string.ai_browser_action_more),
            onClick = { onExpandedChange(!expanded) },
            iconSize = SizeIconEntry,
            tint = AppColors.onSurface,
            containerColor = if (expanded) AppColors.surfaceContainerHigh else Color.Unspecified,
            material = false,
        )
        AppListPopup(
            show = expanded,
            onDismissRequest = { onExpandedChange(false) },
            groups = groups,
            position = AppPopupPosition.CONTEXT_MENU,
            alignment = AppPopupAlignment.TOP_END,
        )
    }
}

/**
 * 构造一条浏览器菜单项。
 *
 * 菜单行首图标与标题同色系：普通项取次级文字色，危险项取错误色，禁用项取统一禁用色；
 * 选中后先关闭弹层再执行动作，确保下一次展开不被残留动作打断。
 *
 * @param text 菜单标题
 * @param iconRes 行首图标资源
 * @param enabled 是否可用
 * @param alert 是否危险操作
 * @param onClick 动作回调
 * @return 菜单条目
 * @author Joker.X
 */
@Composable
private fun browserMenuItem(
    text: String,
    @DrawableRes iconRes: Int,
    enabled: Boolean,
    alert: Boolean = false,
    onClick: () -> Unit,
): AppDropdownItem {
    val tint = when {
        !enabled -> AppColors.disabledOnSurface
        alert -> AppColors.error
        else -> AppColors.onSurfaceVariantSummary
    }
    return AppDropdownItem(
        text = text,
        enabled = enabled,
        alert = alert,
        icon = { iconModifier ->
            CommonIcon(
                resId = iconRes,
                contentDescription = null,
                modifier = iconModifier,
                size = null,
                tint = tint,
            )
        },
        onClick = onClick,
    )
}
