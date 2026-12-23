package com.joker.defthand.core.ui.component.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.resource.R
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import kotlinx.coroutines.launch

/**
 * 整页表单骨架。标题栏、系统返回和确认弹窗由 ViewModel 提供的确认状态驱动。
 * @param title 页面标题
 * @param subtitle 页面副标题
 * @param saving 提交期间禁用提交、重置与返回
 * @param dirty 返回前是否需要拦截
 * @param confirmation 当前等待确认的重置或放弃操作
 * @param onBackRequest 返回请求，由 ViewModel 决定直接退出或进入放弃确认
 * @param onSave 提交并返回首个错误所在的正文条目下标，无错误时返回空值
 * @param onResetRequest 请求重置，为空时隐藏重置按钮
 * @param onConfirmDiscard 确认放弃修改
 * @param onConfirmReset 确认重置表单
 * @param onDismissConfirmation 关闭确认框
 * @param saveEnabled 当前草稿是否允许保存，不影响重置与返回
 * @param actionRunning 辅助任务独占草稿时禁用保存和重置，保留返回入口
 * @param actions 业务扩展操作
 * @param topBarBottomContent 顶栏下方的固定内容，例如标签栏
 * @param focusIndex 校验失败后需要滚动定位的正文条目下标，由最新组合状态解析
 * @param onFocusHandled 完成定位滚动后的回调，用于消费待定位目标
 * @param content 表单正文，业务字段按 saving 控制编辑状态
 * @param body 自定义正文容器，提供时替代默认的单列表正文并接管内边距与滚动
 */
@Composable
fun AppFormScaffold(
    title: String,
    subtitle: String = "",
    saving: Boolean,
    dirty: Boolean,
    confirmation: FormConfirmation,
    onBackRequest: () -> Unit,
    onSave: () -> Int?,
    onResetRequest: (() -> Unit)? = null,
    onConfirmDiscard: () -> Unit,
    onConfirmReset: () -> Unit,
    onDismissConfirmation: () -> Unit,
    actionRunning: Boolean = false,
    saveEnabled: Boolean = true,
    focusIndex: Int? = null,
    onFocusHandled: () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    topBarBottomContent: @Composable () -> Unit = {},
    body: (@Composable (PaddingValues) -> Unit)? = null,
    content: LazyListScope.() -> Unit = {},
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    // 保存校验失败或业务校验失败后按条目下标定位到首个错误字段。
    LaunchedEffect(focusIndex) {
        if (focusIndex != null && focusIndex >= 0) {
            // MiuixPageLazyColumn 在正文前插入一个边缘占位。
            state.scrollToItem(focusIndex + 1)
            onFocusHandled()
        }
    }
    val requestBack: () -> Unit = {
        focus.clearFocus()
        onBackRequest()
    }
    BackHandler(
        enabled = (dirty || saving || actionRunning) && confirmation == FormConfirmation.None,
        onBack = requestBack,
    )
    AppScaffold(
        titleText = title,
        subtitle = subtitle,
        onBackClick = requestBack,
        contentShouldConsumePadding = true,
        topBarBottomContent = topBarBottomContent,
        topBarActions = {
            actions()
            if (onResetRequest != null) {
                AppIconButton(
                    painter = painterResource(R.drawable.ic_tabler_restore),
                    contentDescription = stringResource(R.string.form_reset_title),
                    enabled = !saving && !actionRunning,
                    onClick = {
                        focus.clearFocus()
                        onResetRequest()
                    },
                )
            }
            AppIconButton(
                painter = painterResource(R.drawable.ic_tabler_check),
                contentDescription = stringResource(if (saving) R.string.form_saving else R.string.form_save),
                enabled = saveEnabled && !saving && !actionRunning,
                onClick = {
                    focus.clearFocus()
                    onSave()?.takeIf { it >= 0 }?.let { index ->
                        // MiuixPageLazyColumn 在正文前插入一个边缘占位。
                        scope.launch { state.scrollToItem(index + 1) }
                    }
                },
            )
        },
    ) { padding ->
        if (body != null) {
            Box(modifier = Modifier.fillMaxSize().imePadding()) {
                body(padding)
            }
        } else {
            MiuixPageLazyColumn(
                modifier = Modifier.imePadding(),
                state = state,
                contentPadding = padding,
                content = content,
            )
        }
    }
    AppConfirmDialog(
        show = confirmation == FormConfirmation.Reset,
        onDismissRequest = onDismissConfirmation,
        title = stringResource(R.string.form_reset_title),
        summary = stringResource(R.string.form_reset_message),
        confirmText = stringResource(R.string.form_reset),
        cancelText = stringResource(R.string.action_cancel),
        confirmEnabled = !saving,
        destructive = true,
        onConfirm = onConfirmReset,
    )
    AppConfirmDialog(
        show = confirmation == FormConfirmation.Discard,
        onDismissRequest = onDismissConfirmation,
        title = stringResource(R.string.form_discard_title),
        summary = stringResource(R.string.form_discard_message),
        confirmText = stringResource(R.string.form_discard),
        cancelText = stringResource(R.string.action_cancel),
        confirmEnabled = !saving,
        destructive = true,
        onConfirm = onConfirmDiscard,
    )
}
