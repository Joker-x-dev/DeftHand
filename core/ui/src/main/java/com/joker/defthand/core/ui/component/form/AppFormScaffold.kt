package com.joker.defthand.core.ui.component.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.resource.R
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.dialog.AppConfirmDialog
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import kotlinx.coroutines.launch

/**
 * 整页表单骨架。标题栏与系统返回共享未保存保护，重置只在确认后执行。
 * @param title 页面标题
 * @param saving 提交期间禁用提交、重置与返回
 * @param dirty 返回前是否确认放弃修改
 * @param onBack 返回事件
 * @param onSave 提交并返回首个错误所在的正文条目下标，无错误时返回空值
 * @param onReset 恢复保存基准，为空时隐藏重置按钮
 * @param actions 业务扩展操作
 * @param content 表单正文，业务字段按 saving 控制编辑状态
 */
@Composable
fun AppFormScaffold(
    title: String,
    saving: Boolean,
    dirty: Boolean,
    onBack: () -> Unit,
    onSave: () -> Int?,
    onReset: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var reset by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    val requestBack: () -> Unit = {
        if (!saving) {
            focus.clearFocus()
            if (dirty) discard = true else onBack()
        }
    }
    BackHandler(enabled = (dirty || saving) && !discard && !reset, onBack = requestBack)
    AppScaffold(
        titleText = title,
        onBackClick = requestBack,
        contentShouldConsumePadding = true,
        topBarActions = {
            actions()
            if (onReset != null) {
                AppIconButton(
                    painter = painterResource(R.drawable.ic_tabler_restore),
                    contentDescription = stringResource(R.string.form_reset_title),
                    enabled = !saving,
                    onClick = {
                        focus.clearFocus()
                        reset = true
                    },
                )
            }
            AppIconButton(
                painter = painterResource(R.drawable.ic_tabler_check),
                contentDescription = stringResource(if (saving) R.string.form_saving else R.string.form_save),
                enabled = !saving,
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
        MiuixPageLazyColumn(
            modifier = Modifier.imePadding(),
            state = state,
            contentPadding = padding,
            content = content,
        )
    }
    AppConfirmDialog(
        show = reset || discard,
        onDismissRequest = {
            reset = false
            discard = false
        },
        title = stringResource(if (discard) R.string.form_discard_title else R.string.form_reset_title),
        summary = stringResource(if (discard) R.string.form_discard_message else R.string.form_reset_message),
        confirmText = stringResource(if (discard) R.string.form_discard else R.string.form_reset),
        cancelText = stringResource(R.string.action_cancel),
        confirmEnabled = !saving,
        destructive = true,
        onConfirm = { if (discard) onBack() else onReset?.invoke() },
    )
}
