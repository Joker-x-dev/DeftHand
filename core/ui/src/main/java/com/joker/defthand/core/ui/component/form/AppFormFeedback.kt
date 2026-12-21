package com.joker.defthand.core.ui.component.form

import androidx.annotation.StringRes
import com.joker.defthand.core.state.AppSnackbar

/**
 * 仅反馈提交结果，避免直接显示包含请求参数的异常消息。
 * @param result 持久化结果
 * @param success 成功提示资源
 * @param failure 失败提示资源
 */
fun showFormFeedback(result: Result<*>, @StringRes success: Int, @StringRes failure: Int) {
    AppSnackbar.show(resId = if (result.isSuccess) success else failure)
}
