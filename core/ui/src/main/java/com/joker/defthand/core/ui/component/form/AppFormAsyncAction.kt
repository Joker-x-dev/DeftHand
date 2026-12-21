package com.joker.defthand.core.ui.component.form

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.resource.R
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference

/**
 * 可取消的表单辅助操作，进度与取消使用独立行。
 * @param title 操作标题
 * @param status 当前状态文案，空闲时传空字符串可使用摘要行
 * @param running 是否正在执行
 * @param enabled 是否允许启动
 * @param onStart 启动操作
 * @param summary 空闲时的业务结果
 * @param summaryColor 结果语义颜色
 * @param onCancel 取消当前操作
 */
@Composable
fun AppFormAsyncAction(
    title: String,
    status: String,
    running: Boolean,
    enabled: Boolean,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    summary: String? = null,
    summaryColor: Color? = null,
) {
    AppFormGroup {
        item(key = "action", showDivider = running) {
            if (running || (enabled && status.isNotBlank() && summary == null)) {
                AppStatusSwitchingPreference(
                    title = title,
                    status = status,
                    switching = running,
                    onClick = if (running) null else onStart,
                )
            } else {
                AppBasicComponent(
                    title = title,
                    summary = summary,
                    summaryColor = summaryColor,
                    enabled = enabled,
                    onClick = onStart,
                )
            }
        }
        animatedFormItem(key = "cancel", expanded = running) {
            AppBasicComponent(
                title = stringResource(R.string.action_cancel),
                enabled = running,
                onClick = onCancel,
            )
        }
    }
}
