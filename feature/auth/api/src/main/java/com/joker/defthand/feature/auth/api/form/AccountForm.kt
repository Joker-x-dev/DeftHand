package com.joker.defthand.feature.auth.api.form

import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.core.foundation.util.validation.ValidationUtil
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.auth.api.R as AuthRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 账号任务按实际输入字段划分，登录与绑定邮箱共用验证码规则。 */
enum class AccountTask {
    /** 账号密码登录。 */
    PasswordLogin,
    /** 验证码登录或绑定邮箱。 */
    EmailCode,
    /** 注册或重置密码。 */
    SetPassword,
    /** 登录态修改密码。 */
    UpdatePassword,
}

/** 账号表单的错误定位字段。 */
enum class AccountField {
    /** 邮箱。 */
    Email,
    /** 邮箱验证码。 */
    Code,
    /** 旧密码。 */
    OldPassword,
    /** 登录密码或新密码。 */
    Password,
    /** 二次确认密码。 */
    Confirmation,
}

/**
 * 仅在当前页面内存中保存的账号输入。
 * @property email 收件邮箱
 * @property code 邮箱验证码
 * @property oldPassword 已有密码
 * @property password 登录或设置的密码
 * @property confirmation 确认密码
 */
data class AccountDraft(
    val email: String = "",
    val code: String = "",
    val oldPassword: String = "",
    val password: String = "",
    val confirmation: String = "",
) {
    /** @return 供底部操作按钮判定页面是否已有输入 */
    fun hasInput(): Boolean = email.isNotEmpty() || code.isNotEmpty() || oldPassword.isNotEmpty() ||
        password.isNotEmpty() || confirmation.isNotEmpty()

    /** @return 不含用户凭据的调试描述 */
    override fun toString(): String = "AccountDraft(…)"
}

/**
 * 底部提交型账号表单，无重置与退出确认。请求回调通过 ResultHandler 的 onFinally 解锁。
 * @param task 账号任务
 * @param requiresOldPassword 当前账号是否已设置密码
 */
class AccountForm(
    private val task: AccountTask,
    private val requiresOldPassword: () -> Boolean = { false },
) {
    /** 首次提交前，发送验证码只校验邮箱。 */
    private var submitted = false

    /** 统一维护草稿和校验结果。 */
    private val controller = FormController<AccountDraft, AccountField, Int>(AccountDraft()) { draft ->
        validate(draft)
    }

    /** 当前请求互斥锁。 */
    private val busy = MutableStateFlow(false)

    /** 当前输入。 */
    val draft = controller.value

    /** 错误资源按页面顺序排列。 */
    val errors = controller.errors

    /** 防止提交、获取图形验证码和发送邮件并发。 */
    val pending = busy.asStateFlow()

    /** @param change 从最新草稿计算新值，提交期间拒绝写入 */
    fun edit(change: (AccountDraft) -> AccountDraft) {
        if (!busy.value) controller.update(change(draft.value))
    }

    /** @return 校验通过并锁定的快照，重复提交或校验失败时为空 */
    fun beginSubmit(): AccountDraft? {
        if (busy.value) return null
        submitted = true
        if (controller.validate() != null) return null
        busy.value = true
        return draft.value
    }

    /**
     * 发码不受密码、确认密码或邮箱验证码错误阻塞。修改密码使用账号已绑定的邮箱。
     * @param seconds 当前发送倒计时
     * @return 是否可开始发码相关请求
     */
    fun beginCodeRequest(seconds: Int): Boolean {
        if (busy.value || seconds > 0) return false
        if (task != AccountTask.UpdatePassword) {
            controller.validate()
            if (AccountField.Email in errors.value) return false
        }
        busy.value = true
        return true
    }

    /** 完成本次网络调用，失败时保留输入。 */
    fun finishRequest() {
        busy.value = false
    }

    /**
     * @param value 当前输入
     * @return 本次操作涉及的字段错误
     */
    private fun validate(value: AccountDraft): Map<AccountField, Int> = buildMap {
        val updating = task == AccountTask.UpdatePassword
        if (!updating && !ValidationUtil.isValidEmail(value.email)) {
            put(AccountField.Email, CoreRes.string.invalid_email)
        }
        if (!submitted) return@buildMap
        val invalidCode = !ValidationUtil.isValidSmsCode(value.code)
        if (!updating && task != AccountTask.PasswordLogin && invalidCode) {
            put(AccountField.Code, CoreRes.string.invalid_verification_code)
        }
        if (updating && requiresOldPassword() && value.oldPassword.isEmpty()) {
            put(AccountField.OldPassword, AuthRes.string.api_old_password_required)
        }
        if (task != AccountTask.EmailCode && !ValidationUtil.isValidPassword(value.password)) {
            put(AccountField.Password, CoreRes.string.invalid_password)
        }
        if (updating || task == AccountTask.SetPassword) {
            if (value.confirmation.isEmpty()) {
                put(AccountField.Confirmation, AuthRes.string.api_confirm_password_required)
            } else if (value.password != value.confirmation) {
                put(AccountField.Confirmation, CoreRes.string.password_mismatch)
            }
        }
        if (updating && invalidCode) put(AccountField.Code, CoreRes.string.invalid_verification_code)
    }
}
