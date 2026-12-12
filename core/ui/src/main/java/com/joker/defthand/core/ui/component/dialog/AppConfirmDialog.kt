package com.joker.defthand.core.ui.component.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppDialogAction
import com.joker.defthand.core.state.AppDialogOptions
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import io.github.suqi8.coui.kmp.basic.Scaffold
import io.github.suqi8.coui.kmp.basic.VerticalDivider
import io.github.suqi8.coui.kmp.layout.DialogButtonBar
import io.github.suqi8.coui.kmp.layout.DialogDefaults

/**
 * 普通确认对话框。
 *
 * 内部承载 [AppDialog]（COUI OverlayDialog）：标题、摘要与按钮栏的排版、面板材质、
 * 遮罩、返回键处理和宽屏双列全部沿用 COUI 默认值。按钮角色由 [buildDialogBarActions] 统一映射，
 * 调用方只声明按钮文案、可用状态与主次语义，不再自行排列 COUI 按钮槽。
 *
 * 默认按「取消在左、确认在右」的顺序排版；[destructive] 为 true 时确认按钮落在 COUI 的 neutral 位
 * 并使用错误色，取消固定在 negative 位。
 *
 * @param show 是否显示
 * @param onDismissRequest 点击遮罩或返回键时的关闭回调
 * @param title 标题，为空时不展示
 * @param summary 摘要，为空时不展示
 * @param actions 操作按钮列表，为空时不展示按钮栏
 * @param destructive 确认操作是否为危险操作
 * @param modifier 修饰符
 * @param wide 是否启用宽屏双列布局，横屏时标题摘要与按钮分列展示
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调，为空时回落到 [AppDialogOptions.onDismissFinished]
 * @author Joker.X
 */
@Composable
fun AppConfirmDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String? = null,
    summary: String? = null,
    actions: List<AppDialogAction> = emptyList(),
    destructive: Boolean = false,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
    customContent: (@Composable () -> Unit)? = null,
) {
    // 宽屏双列只在横屏生效，与状态对话框的呈现规则保持一致。
    val windowSize = LocalWindowInfo.current.containerDpSize
    val twoColumn = wide && windowSize.width > windowSize.height
    val barActions = buildDialogBarActions(actions, destructive)
    AppDialog(
        show = show,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        title = title,
        summary = summary,
        titleColor = options.titleColor ?: DialogDefaults.titleColor(),
        summaryColor = options.summaryColor ?: DialogDefaults.summaryColor(),
        backgroundColor = options.backgroundColor ?: DialogDefaults.backgroundColor(),
        enableWindowDim = options.enableWindowDim,
        onDismissFinished = onDismissFinished ?: options.onDismissFinished,
        outsideMargin = options.outsideMargin ?: DialogDefaults.outsideMargin,
        insideMargin = options.insideMargin ?: DialogDefaults.insideMargin,
        defaultWindowInsetsPadding = options.defaultWindowInsetsPadding,
        maxWidth = if (wide) AppDialogDefaults.WideMaxWidth else options.maxWidth,
        largeScreen = options.largeScreen,
        cornerRadius = options.cornerRadius,
        customContent = customContent,
        content = {
            if (actions.isNotEmpty()) {
                if (twoColumn) {
                    WideConfirmLayout(
                        title = title,
                        summary = summary,
                        barActions = barActions,
                    )
                } else {
                    DialogButtonBar(
                        negative = barActions.negative,
                        positive = barActions.positive,
                        neutral = barActions.neutral,
                    )
                }
            }
        },
    )
}

/**
 * 标准双按钮确认对话框。
 *
 * 取消按钮默认显示，可通过 [onCancel] 为 null 关闭取消入口；确认与取消都先执行业务回调，
 * 再调用 [onDismissRequest] 关闭对话框，避免回调读取到已被清空的目标状态。
 *
 * @param show 是否显示
 * @param onDismissRequest 关闭回调
 * @param title 标题，为空时不展示
 * @param summary 摘要，为空时不展示
 * @param confirmText 确认按钮文案，默认 [AppDialogDefaults.ConfirmText]
 * @param cancelText 取消按钮文案，默认 [AppDialogDefaults.CancelText]
 * @param confirmEnabled 确认按钮是否可点击
 * @param destructive 确认操作是否为危险操作
 * @param onConfirm 确认回调
 * @param onCancel 取消回调，为 null 时不展示取消按钮
 * @param modifier 修饰符
 * @param wide 是否启用宽屏双列布局
 * @param options 外观配置
 * @param onDismissFinished 关闭动画完成回调
 * @author Joker.X
 */
@Composable
fun AppConfirmDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    title: String? = null,
    summary: String? = null,
    confirmText: String = AppDialogDefaults.ConfirmText,
    cancelText: String = AppDialogDefaults.CancelText,
    confirmEnabled: Boolean = true,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onCancel: (() -> Unit)? = {},
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    options: AppDialogOptions = AppDialogOptions(),
    onDismissFinished: (() -> Unit)? = null,
    customContent: (@Composable () -> Unit)? = null,
) {
    val actions = buildList {
        onCancel?.let { cancel ->
            add(
                AppDialogAction(
                    text = cancelText,
                    onClick = {
                        cancel.invoke()
                        onDismissRequest()
                    },
                )
            )
        }
        add(
            AppDialogAction(
                text = confirmText,
                enabled = confirmEnabled,
                isPrimary = true,
                onClick = {
                    onConfirm.invoke()
                    onDismissRequest()
                },
            )
        )
    }
    AppConfirmDialog(
        show = show,
        onDismissRequest = onDismissRequest,
        title = title,
        summary = summary,
        actions = actions,
        destructive = destructive,
        modifier = modifier,
        wide = wide,
        options = options,
        onDismissFinished = onDismissFinished,
        customContent = customContent,
    )
}

/**
 * 宽屏双列确认布局。
 *
 * 左侧展示标题与摘要，右侧展示操作按钮；仅在 [AppConfirmDialog] 的横屏宽屏分支使用。
 *
 * @param title 标题
 * @param summary 摘要
 * @param barActions 按钮栏角色配置
 * @author Joker.X
 */
@Composable
private fun WideConfirmLayout(
    title: String?,
    summary: String?,
    barActions: DialogBarActions,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            title?.let { value ->
                AppText(
                    modifier = Modifier.fillMaxWidth(),
                    text = value,
                    level = AppTextLevel.SUBTITLE,
                    color = AppColors.onBackground,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
            summary?.let { value ->
                Spacer(Modifier.height(SpaceVerticalSmall))
                AppText(
                    modifier = Modifier.fillMaxWidth(),
                    text = value,
                    level = AppTextLevel.BODY,
                    color = AppColors.onSurfaceSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        VerticalDivider(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = SpaceHorizontalLarge),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.Center,
        ) {
            DialogButtonBar(
                negative = barActions.negative,
                positive = barActions.positive,
                neutral = barActions.neutral,
            )
        }
    }
}

/**
 * 普通确认对话框浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AppConfirmDialogPreview() {
    AppTheme {
        Scaffold {
            AppConfirmDialog(
                show = true,
                onDismissRequest = {},
                title = "删除确认",
                summary = "删除后不可恢复，是否继续？",
                confirmText = "删除",
                destructive = true,
                onConfirm = {},
                wide = false,
            )
        }
    }
}
