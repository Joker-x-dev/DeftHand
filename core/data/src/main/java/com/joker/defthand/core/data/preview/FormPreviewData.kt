package com.joker.defthand.core.data.preview

import androidx.compose.runtime.Immutable
import androidx.compose.ui.tooling.preview.PreviewParameterProvider

/**
 * 表单页预览输入。
 *
 * 登录、注册、短信登录、找回密码与绑定邮箱五个表单页的输入结构高度一致，
 * 字段差异只是子集，因此共用一份预览输入，避免各页面各写一段内联假数据。
 *
 * @param email 邮箱或账号
 * @param verificationCode 验证码
 * @param password 密码
 * @param confirmPassword 确认密码
 * @param isEmailValid 邮箱格式是否有效
 * @param isSubmitEnabled 是否满足提交条件
 * @param countdownSeconds 验证码倒计时剩余秒数，0 表示未在倒计时
 * @author Joker.X
 */
@Immutable
data class FormPreviewState(
    val email: String = "",
    val verificationCode: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isEmailValid: Boolean = false,
    val isSubmitEnabled: Boolean = false,
    val countdownSeconds: Int = 0,
)

/** 初始空表单。 */
val previewFormEmpty: FormPreviewState = FormPreviewState()

/** 已填写且满足提交条件的表单。 */
val previewFormFilled: FormPreviewState = FormPreviewState(
    email = "joker@defthand.app",
    verificationCode = "8642",
    password = "DeftHand2025",
    confirmPassword = "DeftHand2025",
    isEmailValid = true,
    isSubmitEnabled = true,
)

/** 验证码已发送、正在倒计时的表单。 */
val previewFormCounting: FormPreviewState = FormPreviewState(
    email = "joker@defthand.app",
    isEmailValid = true,
    countdownSeconds = 48,
)

/**
 * 表单页预览参数提供者。
 *
 * 覆盖空表单、已填写可提交与倒计时中三种输入，供登录、注册、短信登录、
 * 找回密码与绑定邮箱页面共用。
 *
 * @author Joker.X
 */
class FormPreviewStateParameterProvider : PreviewParameterProvider<FormPreviewState> {

    /** 空表单、已填写与倒计时三组稳定输入。 */
    override val values: Sequence<FormPreviewState>
        get() = sequenceOf(
            previewFormEmpty,
            previewFormFilled,
            previewFormCounting,
        )
}
