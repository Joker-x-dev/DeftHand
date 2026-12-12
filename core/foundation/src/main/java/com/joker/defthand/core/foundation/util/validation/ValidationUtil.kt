package com.joker.defthand.core.foundation.util.validation

/**
 * 验证工具类
 * 提供登录、注册、绑定邮箱等表单场景的通用校验规则
 *
 * @author Joker.X
 */
object ValidationUtil {

    /**
     * 验证手机号是否有效
     *
     * @param phone 手机号
     * @return 是否有效
     * @author Joker.X
     */
    fun isValidPhone(phone: String): Boolean {
        return phone.matches(Regex("^1[3-9]\\d{9}$"))
    }

    /**
     * 验证邮箱验证码是否有效
     * 验证码为 4 位数字
     *
     * @param code 验证码
     * @return 是否有效
     * @author Joker.X
     */
    fun isValidSmsCode(code: String): Boolean {
        return code.length == 4 && code.all { it.isDigit() }
    }

    /**
     * 验证图形验证码是否有效
     * 验证码为 4 位数字或字母
     *
     * @param code 验证码
     * @return 是否有效
     * @author Joker.X
     */
    fun isValidImageCode(code: String): Boolean {
        return code.length == 4 && code.all { it.isLetterOrDigit() }
    }

    /**
     * 验证邮箱地址是否有效
     *
     * @param email 邮箱地址
     * @return 是否有效
     * @author Joker.X
     */
    fun isValidEmail(email: String): Boolean {
        return email.matches(Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+$"))
    }

    /**
     * 验证密码是否有效
     * 密码长度至少为 6 位
     *
     * @param password 密码
     * @return 是否有效
     * @author Joker.X
     */
    fun isValidPassword(password: String): Boolean {
        return password.length >= 6
    }
}
