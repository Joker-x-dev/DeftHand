package com.joker.defthand.core.ui.component.dialog

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogListItem
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.material.rememberDialogPanelMaterial
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.layout.DialogDefaults
import io.github.suqi8.coui.kmp.layout.ListDialogItem
import io.github.suqi8.coui.kmp.overlay.OverlayListDialog

/**
 * 列表选择对话框。
 *
 * 内部承载 COUI OverlayListDialog：整行胶囊按钮、可选摘要、按钮栏、遮罩与面板材质全部沿用
 * COUI 默认值。条目点击回调只透传下标，对话框不会自行关闭；调用方在
 * [onItemClick] 中修改外部 show 状态，与原有列表弹窗的收起时机一致。
 *
 * 按钮角色由 [buildDialogBarActions] 统一映射，默认「取消在左、确认在右」。
 *
 * @param show 是否显示
 * @param items 条目列表
 * @param onItemClick 条目点击回调，参数为条目下标
 * @param onDismissRequest 点击遮罩或返回键时的关闭回调
 * @param title 标题，为空时不展示
 * @param summary 摘要，为空时不展示
 * @param actions 底部操作按钮列表，为空时不展示按钮栏
 * @param destructive 确认操作是否为危险操作
 * @param modifier 修饰符
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调，为空时回落到 [AppDialogOptions.onDismissFinished]
 * @author Joker.X
 */
@Composable
fun AppListDialog(
    show: Boolean,
    items: List<AppDialogListItem>,
    onItemClick: (Int) -> Unit,
    onDismissRequest: () -> Unit,
    title: String? = null,
    summary: String? = null,
    actions: List<AppDialogAction> = emptyList(),
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
) {
    val barActions = buildDialogBarActions(actions, destructive)
    val material = rememberDialogPanelMaterial(
        backgroundColor = options.backgroundColor ?: DialogDefaults.backgroundColor(),
    )
    OverlayListDialog(
        show = show,
        items = items.map { item ->
            ListDialogItem(
                text = item.text,
                summary = item.summary,
                enabled = item.enabled,
            )
        },
        onItemClick = onItemClick,
        modifier = modifier,
        backgroundModifier = material.backgroundModifier,
        title = title,
        titleColor = options.titleColor ?: DialogDefaults.titleColor(),
        summary = summary,
        summaryColor = options.summaryColor ?: DialogDefaults.summaryColor(),
        negative = barActions.negative,
        positive = barActions.positive,
        neutral = barActions.neutral,
        backgroundColor = material.backgroundColor,
        enableWindowDim = options.enableWindowDim,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished ?: options.onDismissFinished,
        materialStroke = material.materialStroke,
    )
}

/**
 * 列表选择对话框浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppListDialogPreview() {
    AppTheme {
        Scaffold {
            AppListDialog(
                show = true,
                items = listOf(
                    AppDialogListItem(text = "规则方案", summary = "按规则组执行", enabled = true),
                    AppDialogListItem(text = "录制方案", enabled = true),
                    AppDialogListItem(text = "已下线方案", enabled = false),
                ),
                onItemClick = {},
                onDismissRequest = {},
                title = "选择方案类型",
                actions = listOf(
                    AppDialogAction(
                        text = AppDialogState.DefaultCancelText,
                        onClick = {},
                    ),
                ),
            )
        }
    }
}
