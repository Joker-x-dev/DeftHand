package com.joker.defthand.feature.auth.api.form

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 账号任务校验范围、错误恢复与异步互斥。 */
class AccountFormTest {
    /** 发送验证码仅提示邮箱错误，不阻塞于未填写的密码。 */
    @Test
    fun emailOnlyBeforeSubmission() {
        val form = AccountForm(AccountTask.SetPassword)
        form.edit { it.copy(email = "bad") }
        assertTrue(form.errors.value.isEmpty())
        assertFalse(form.beginCodeRequest(0))
        assertEquals(listOf(AccountField.Email), form.errors.value.keys.toList())
        form.edit { it.copy(email = "a@example.org") }
        assertTrue(form.errors.value.isEmpty())
        assertTrue(form.beginCodeRequest(0))
        assertFalse(form.beginCodeRequest(0))
        assertNull(form.beginSubmit())
        form.finishRequest()
        assertFalse(form.beginCodeRequest(5))
    }

    /** 注册和重置密码同时反馈全部错误，逐项更正后清除。 */
    @Test
    fun collectsAndRevalidatesFieldsInOrder() {
        val form = AccountForm(AccountTask.SetPassword)
        form.edit { it.copy(email = "bad", code = "123", password = "abc", confirmation = "xyz") }
        assertNull(form.beginSubmit())
        assertEquals(
            listOf(AccountField.Email, AccountField.Code, AccountField.Password, AccountField.Confirmation),
            form.errors.value.keys.toList(),
        )
        form.edit { it.copy(email = "a@example.org", code = "0123", password = "abcdef") }
        assertEquals(setOf(AccountField.Confirmation), form.errors.value.keys)
        assertTrue(form.beginCodeRequest(0))
        form.finishRequest()
        form.edit { it.copy(confirmation = "abcdef") }
        assertTrue(form.errors.value.isEmpty())
        assertNotNull(form.beginSubmit())
    }

    /** 旧密码仅在已设置密码时必填，不套用新密码长度约束。 */
    @Test
    fun requiresOldPasswordOnlyWhenVisible() {
        var hasPassword = true
        val form = AccountForm(AccountTask.UpdatePassword) { hasPassword }
        form.edit { it.copy(code = "1234", password = "abcdef", confirmation = "abcdef") }
        assertNull(form.beginSubmit())
        assertEquals(setOf(AccountField.OldPassword), form.errors.value.keys)
        form.edit { it.copy(oldPassword = "x") }
        assertNotNull(form.beginSubmit())
        form.finishRequest()
        hasPassword = false
        form.edit { it.copy(oldPassword = "") }
        assertNotNull(form.beginSubmit())
    }

    /** 登录期间拒绝编辑和重复点击，网络结束后可以原样重试。 */
    @Test
    fun freezesPasswordLoginUntilCompletion() {
        val form = AccountForm(AccountTask.PasswordLogin)
        form.edit { it.copy(email = "a@example.org", password = "abcdef") }
        val snapshot = assertNotNull(form.beginSubmit())
        form.edit { it.copy(password = "changed") }
        assertNull(form.beginSubmit())
        assertEquals(snapshot, form.draft.value)
        assertFalse(snapshot.toString().contains(snapshot.password))
        form.finishRequest()
        assertEquals(snapshot, form.beginSubmit())
    }

    /** 验证码登录与绑定邮箱只接受四位数字。 */
    @Test
    fun validatesEmailCodeWithoutPassword() {
        val form = AccountForm(AccountTask.EmailCode)
        for (code in listOf("", "123", "abcd", "12345")) {
            form.edit { it.copy(email = "a@example.org", code = code) }
            assertNull(form.beginSubmit())
            assertEquals(setOf(AccountField.Code), form.errors.value.keys)
        }
        form.edit { it.copy(code = "0000") }
        assertNotNull(form.beginSubmit())
    }
}
