package com.joker.defthand.core.base.viewmodel

import com.joker.defthand.core.base.form.FormConfirmation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 整页表单返回、重置与放弃确认流程。 */
class BaseFormViewModelTest {
    /** @return 带保存基准和退出计数的表单 ViewModel */
    private fun viewModel() = TestFormViewModel()

    /** 无未保存修改时返回直接退出，不弹出确认框。 */
    @Test
    fun backWithoutChangesExitsDirectly() {
        val vm = viewModel()
        vm.requestBack()
        assertEquals(1, vm.exitCount)
        assertEquals(FormConfirmation.None, vm.confirmation.value)
    }

    /** 有未保存修改时返回进入放弃确认，取消后保留草稿。 */
    @Test
    fun backWithChangesRequiresDiscardConfirmation() {
        val vm = viewModel()
        vm.edit("draft")
        vm.requestBack()
        assertEquals(FormConfirmation.Discard, vm.confirmation.value)
        assertEquals(0, vm.exitCount)
        vm.dismissConfirmation()
        assertEquals(FormConfirmation.None, vm.confirmation.value)
        assertEquals("draft", vm.draft.value)
        vm.requestBack()
        vm.confirmDiscard()
        assertEquals(1, vm.exitCount)
        assertEquals(FormConfirmation.None, vm.confirmation.value)
    }

    /** 重置确认后恢复保存基准并清除校验错误。 */
    @Test
    fun resetConfirmationRestoresBaseline() {
        val vm = viewModel()
        vm.edit("")
        vm.save()
        assertTrue(vm.errors.value.isNotEmpty())
        vm.requestReset()
        assertEquals(FormConfirmation.Reset, vm.confirmation.value)
        vm.confirmReset()
        assertEquals(FormConfirmation.None, vm.confirmation.value)
        assertEquals("initial", vm.draft.value)
        assertTrue(vm.errors.value.isEmpty())
    }

    /** 与当前确认状态不匹配的确认动作不会执行。 */
    @Test
    fun mismatchedConfirmationDoesNothing() {
        val vm = viewModel()
        vm.edit("draft")
        vm.requestReset()
        vm.confirmDiscard()
        assertEquals(0, vm.exitCount)
        assertEquals(FormConfirmation.Reset, vm.confirmation.value)
        vm.dismissConfirmation()
        vm.requestBack()
        vm.confirmReset()
        assertEquals("draft", vm.draft.value)
        assertEquals(FormConfirmation.Discard, vm.confirmation.value)
    }

    /** 记录退出次数并允许测试直接编辑草稿的表单 ViewModel。 */
    private class TestFormViewModel : BaseFormViewModel<String, String, String>(
        "initial",
        { value -> if (value.isBlank()) mapOf("name" to "required") else emptyMap() },
    ) {
        /** 退出编辑页次数。 */
        var exitCount = 0

        /** 编辑草稿。 */
        fun edit(value: String) {
            form.update(value)
        }

        /** @return 提交快照 */
        override suspend fun persist(snapshot: String): String = snapshot

        /** 测试不处理保存反馈。 */
        override fun onResult(result: Result<String>) = Unit

        /** 记录退出次数，替代真实页面返回。 */
        override fun onExit() {
            exitCount++
        }
    }
}
