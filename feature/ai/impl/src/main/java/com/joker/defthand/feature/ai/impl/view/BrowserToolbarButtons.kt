package com.joker.defthand.feature.ai.impl.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconAction
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.core.ui.component.menu.AppDropdownGroup
import com.joker.defthand.core.ui.component.menu.AppDropdownItem
import com.joker.defthand.core.ui.component.menu.AppWindowIconDropdownMenu
import io.github.suqi8.coui.kmp.basic.IconButton

/**
 * 刷新与停止按钮。
 *
 * 加载中显示停止图标，空闲时显示刷新图标；只交叉淡化图标，点击区域与地址胶囊宽度不变。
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
    val tint by animateColorAsState(
        targetValue = if (enabled) AppColors.onSurface else AppColors.disabledOnSecondaryVariant,
        animationSpec = tween(180),
        label = "browser_refresh_tint",
    )
    // 图标按钮使用 minHeight 参数，AppIconButton 未暴露该能力，保留 COUI IconButton。
    IconButton(
        onClick = onClick,
        enabled = enabled,
        minWidth = BrowserToolbarButtonSize,
        minHeight = BrowserToolbarButtonSize,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Crossfade(
            targetState = loading,
            animationSpec = tween(180),
            modifier = Modifier.size(SizeIconEntry),
            label = "browser_refresh_icon",
        ) { isLoading ->
            CommonIcon(
                resId = if (isLoading) {
                    AiImplRes.drawable.ic_tabler_x
                } else {
                    AiImplRes.drawable.ic_tabler_refresh
                },
                contentDescription = null,
                size = SizeIconEntry,
                tint = tint,
            )
        }
    }
}

/**
 * 地址提交按钮。
 *
 * 只在编辑态出现；操作槽保持固定宽度，动画只作用于图标。
 *
 * @param focused 地址是否处于编辑态
 * @param canSubmit 是否允许提交
 * @param onSubmit 提交回调
 * @author Joker.X
 */
@Composable
internal fun BrowserSubmitAction(
    focused: Boolean,
    canSubmit: Boolean,
    onSubmit: () -> Unit,
) {
    Box(
        modifier = Modifier.size(BrowserToolbarButtonSize),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = focused,
            enter = fadeIn() + slideInHorizontally { width -> width / 2 },
            exit = fadeOut() + slideOutHorizontally { width -> width / 2 },
        ) {
            BrowserControlButton(
                iconRes = AiImplRes.drawable.ic_tabler_arrow_right,
                description = stringResource(AiImplRes.string.ai_browser_go),
                enabled = focused && canSubmit,
                onClick = onSubmit,
                size = BrowserToolbarButtonSize,
            )
        }
    }
}

/**
 * 更多操作菜单。
 *
 * 菜单在窗口层渲染，因此不会被网页视图遮挡。
 *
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
    openExternalEnabled: Boolean,
    closePageEnabled: Boolean,
    clearDataEnabled: Boolean,
    onOpenExternal: () -> Unit,
    onClosePage: () -> Unit,
    onClearData: () -> Unit,
) {
    val group = AppDropdownGroup(
        items = listOf(
            AppDropdownItem(
                text = stringResource(AiImplRes.string.ai_browser_open_external),
                enabled = openExternalEnabled,
                onClick = onOpenExternal,
            ),
            AppDropdownItem(
                text = stringResource(AiImplRes.string.ai_browser_close_page),
                enabled = closePageEnabled,
                onClick = onClosePage,
            ),
            AppDropdownItem(
                text = stringResource(AiImplRes.string.ai_browser_clear_data),
                enabled = clearDataEnabled,
                onClick = onClearData,
            ),
        ),
    )
    AppWindowIconDropdownMenu(group = group) {
        CommonIcon(
            resId = AiImplRes.drawable.ic_tabler_dots,
            contentDescription = stringResource(AiImplRes.string.ai_browser_action_more),
            size = SizeIconEntry,
        )
    }
}

/**
 * 工具栏图标按钮。
 *
 * 点击区域固定，图标在禁用时使用禁用色。
 *
 * @param iconRes 图标资源
 * @param description 无障碍描述
 * @param enabled 是否可点击
 * @param onClick 点击回调
 * @param size 点击区域边长
 * @author Joker.X
 */
@Composable
internal fun BrowserControlButton(
    iconRes: Int,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    size: Dp = BrowserToolbarButtonSize,
) {
    // 图标按钮使用 minHeight 参数，AppIconButton 未暴露该能力，保留 COUI IconButton。
    IconButton(
        onClick = onClick,
        enabled = enabled,
        minWidth = size,
        minHeight = size,
    ) {
        CommonIcon(
            resId = iconRes,
            contentDescription = description,
            size = SizeIconAction,
            tint = if (enabled) AppColors.onSurface else AppColors.disabledOnSecondaryVariant,
        )
    }
}