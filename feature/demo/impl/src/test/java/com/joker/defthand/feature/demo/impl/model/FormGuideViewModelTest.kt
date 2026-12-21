package com.joker.defthand.feature.demo.impl.model

import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.feature.demo.impl.view.guideErrorIndex
import com.joker.defthand.feature.demo.impl.viewmodel.FormGuideViewModel
import com.joker.defthand.feature.demo.impl.viewmodel.GuideAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** 表单目录、草稿隔离与首错定位。 */
class FormGuideViewModelTest {
    /** 外部控制器可拒绝启动，只有成功接管的会话才允许取消。 */
    private class SessionForm : BaseFormViewModel<Boolean, Unit, Unit>(false, { emptyMap() }) {
        /** 模拟其他入口正在使用的会话。 */
        val state = MutableStateFlow(true)
        /** 本页停止会话的次数。 */
        var stops = 0
            private set

        /**
         * 尝试取得外部控制器。
         * @param accepted 是否成功取得会话
         */
        fun begin(accepted: Boolean) = launchExternalFormAction(
            state = state,
            active = { it },
            start = { accepted },
            stop = {
                stops++
                state.value = false
            },
        )

        /**
         * @param snapshot 测试草稿
         * @return 未修改的草稿
         */
        override suspend fun persist(snapshot: Boolean) = snapshot

        /**
         * 测试不发送系统提示。
         * @param result 提交结果
         */
        override fun onResult(result: Result<Boolean>) = Unit
    }

    /** 启动失败、外部占用和重复取消均不得停止其他入口。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun cancelsOnlyOwnedSession() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val vm = SessionForm()
            vm.begin(false)
            dispatcher.scheduler.runCurrent()
            vm.cancelFormAction()
            assertFalse(vm.actionRunning.value)
            assertEquals(0, vm.stops)
            assertTrue(vm.state.value)
            vm.begin(true)
            dispatcher.scheduler.runCurrent()
            vm.cancelFormAction()
            vm.cancelFormAction()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(1, vm.stops)
            assertFalse(vm.state.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** 会话启动后持续持锁，两个入口均不可抢占，取消后可重新启动。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun externalSessionLocksUntilTerminalState() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val vm = FormGuideViewModel()
            vm.startSession()
            dispatcher.scheduler.runCurrent()
            vm.checkDraft()
            vm.save()
            assertFalse(vm.checking.value)
            assertEquals(GuideAction.Session, vm.activeAction.value)
            dispatcher.scheduler.advanceTimeBy(4000)
            vm.cancelFormAction()
            vm.checkDraft()
            vm.startSession()
            dispatcher.scheduler.advanceTimeBy(1500)
            assertEquals(GuideAction.Check, vm.activeAction.value)
            vm.cancelFormAction()
            vm.startSession()
            dispatcher.scheduler.advanceUntilIdle()
            assertEquals(null, vm.activeAction.value)
            assertFalse(vm.actionRunning.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** 重复启动、保存和重置受互斥保护，取消后重启不受旧任务清理影响。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun auxiliaryActionOwnsDraftUntilCancelled() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val vm = FormGuideViewModel()
            vm.edit(FormExample.SINGLE, FieldSamples("草稿"))
            vm.checkDraft()
            dispatcher.scheduler.runCurrent()
            vm.checkDraft()
            vm.edit(FormExample.SINGLE, FieldSamples("覆盖"))
            vm.requestReset()
            vm.save()
            assertEquals(FormConfirmation.None, vm.confirmation.value)
            assertEquals("草稿", vm.draft.value.getValue(FormExample.SINGLE).text)
            assertFalse(vm.checking.value)
            assertFalse(vm.saving.value)
            vm.cancelFormAction()
            vm.checkDraft()
            dispatcher.scheduler.runCurrent()
            assertTrue(vm.actionRunning.value)
            vm.requestBack()
            dispatcher.scheduler.advanceUntilIdle()
            assertFalse(vm.actionRunning.value)
            assertEquals(FormConfirmation.Discard, vm.confirmation.value)
        } finally {
            Dispatchers.resetMain()
        }
    }

    /** 提交触发校验，修正后下一个无效控件成为首错。 */
    @Test
    fun validatesInDisplayOrder() {
        val vm = FormGuideViewModel()
        vm.edit(FormExample.PASSWORD, FieldSamples("short"))
        assertFalse(vm.checking.value)
        assertEquals(FormExample.SINGLE, vm.save())
        assertTrue(vm.checking.value)
        vm.edit(FormExample.SINGLE, FieldSamples("valid"))
        assertEquals(FormExample.PASSWORD, vm.save())
    }

    /** 整页输入和选择共同参与校验和还原。 */
    @Test
    fun restoresAllFieldsTogether() {
        val vm = FormGuideViewModel()
        val choices = FieldSamples(index = 2, checked = setOf(0, 1), cycleIndex = 1)
        vm.edit(FormExample.PICKERS, choices)
        vm.edit(FormExample.SWITCH, FieldSamples(flag = true))
        vm.edit(FormExample.MIXED, FieldSamples("示例", flag = true))
        assertEquals(FormExample.SINGLE, vm.save())
        assertEquals("示例", vm.draft.value.getValue(FormExample.MIXED).text)
        assertTrue(vm.draft.value.getValue(FormExample.SWITCH).flag)
        assertEquals(choices, vm.draft.value.getValue(FormExample.PICKERS))
        vm.restore()
        assertTrue(vm.draft.value.isEmpty())
        assertFalse(vm.checking.value)
    }

    /** 收起动态字段后，首错定位跳过隐藏的必填项。 */
    @Test
    fun skipsCollapsedFieldDuringValidation() {
        val vm = FormGuideViewModel()
        vm.edit(FormExample.SINGLE, FieldSamples("示例"))
        vm.edit(FormExample.DROPDOWN, FieldSamples(flag = true))
        assertEquals(FormExample.DROPDOWN, vm.save())
        vm.edit(FormExample.SINGLE, FieldSamples())
        vm.edit(FormExample.DROPDOWN, FieldSamples(flag = false))
        assertTrue(FormExample.DROPDOWN !in vm.errors.value)
        assertEquals(FormExample.SINGLE, vm.save())
    }

    /** 保存时按页面顺序定位双列和动态组的错误。 */
    @Test
    fun findsInvalidGroupInDisplayOrder() {
        val vm = FormGuideViewModel()
        vm.edit(FormExample.SINGLE, FieldSamples("示例"))
        vm.edit(FormExample.REPEAT, FieldSamples(rows = mapOf(1 to "A", 2 to "A")))
        vm.edit(FormExample.RANGE, FieldSamples(lower = "5", upper = "2"))
        assertEquals(FormExample.RANGE, vm.save())
        vm.edit(FormExample.RANGE, FieldSamples(lower = "2", upper = "5"))
        assertEquals(FormExample.REPEAT, vm.save())
    }

    /** 隐藏但未提交的内容仍可恢复，重置后清除隐藏内容及失败开关。 */
    @Test
    fun retainsHiddenDraftOnlyUntilReset() {
        val vm = FormGuideViewModel()
        val key = FormExample.DROPDOWN
        vm.edit(key, FieldSamples(flag = true, text = "未提交"))
        vm.edit(key, vm.draft.value.getValue(key).copy(flag = false))
        assertTrue(vm.isDirty.value)
        assertEquals("未提交", vm.draft.value.getValue(key).text)
        vm.simulate(true)
        vm.restore()
        assertFalse(vm.isDirty.value)
        assertFalse(vm.failure.value)
        assertFalse(key in vm.draft.value)
        vm.edit(key, FieldSamples(flag = true))
        vm.edit(key, FieldSamples())
        assertFalse(vm.isDirty.value)
    }

    /** 隐藏值保存后回到默认选项，与保存基准等价。 */
    @Test
    fun returningToSavedDefaultClearsDirtyFlag() {
        val key = FormExample.DROPDOWN
        val hidden = FieldSamples(text = "保留到保存")
        val draft = mapOf(
            FormExample.SINGLE to FieldSamples("名称"),
            FormExample.MIXED to FieldSamples("确认值"),
            key to hidden,
        )
        val saved = draft.forSubmission()
        assertEquals(hidden, draft[key])
        assertFalse(key in saved)
        assertEquals(draft[FormExample.MIXED], saved[FormExample.MIXED])
        val form = FormController(saved, ::guideErrors)
        form.update(saved.withSample(key, FieldSamples(flag = true)))
        assertTrue(form.isDirty.value)
        form.update(form.value.value.withSample(key, FieldSamples()))
        assertFalse(form.isDirty.value)
        assertEquals(saved, form.value.value)
    }

    /** 重复值按行位置定位，删除非连续标识后同步修正后续字段的位置。 */
    @Test
    fun locatesDynamicRowAndFollowingField() {
        val repeat = FormExample.REPEAT
        val next = FormExample.DROPDOWN
        val rows = (1..25).associate { it * 2 to if (it == 25) "20" else it.toString() }
        val draft = mapOf(repeat to FieldSamples(rows = rows - 6 - 14))
        val first = guideErrors(draft).getValue(repeat).keys.first()
        assertEquals(40, first)
        assertEquals(FormExample.pageFields.indexOf(repeat) + 17, guideErrorIndex(draft, repeat, first))
        assertEquals(FormExample.pageFields.indexOf(next) + 22, guideErrorIndex(draft, next, 0))
        assertEquals(0, guideErrorIndex(draft, FormExample.SINGLE, 0))
        assertEquals(FormExample.pageFields.indexOf(next), guideErrorIndex(emptyMap(), next, 0))
    }

    /** 故障模拟开关开启时返回需要放弃确认。 */
    @Test
    fun failureSwitchRequiresDiscardConfirmation() {
        val vm = FormGuideViewModel()
        vm.simulate(true)
        vm.requestBack()
        assertEquals(FormConfirmation.Discard, vm.confirmation.value)
        vm.dismissConfirmation()
        assertEquals(FormConfirmation.None, vm.confirmation.value)
    }
}
