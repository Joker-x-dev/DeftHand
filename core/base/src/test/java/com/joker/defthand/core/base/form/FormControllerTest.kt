package com.joker.defthand.core.base.form

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** 整页编辑和局部弹层共用的草稿与提交约束。 */
class FormControllerTest {
    /** @return 带必填校验的编辑会话 */
    private fun session() = FormController("initial") { value ->
        if (value.isBlank()) mapOf("name" to "required") else emptyMap()
    }

    /** 不提前报错，首次校验后复验，恢复初值清除提示。 */
    @Test
    fun validatesAfterFirstAttempt() {
        val form = session()
        form.update("")
        assertTrue(form.errors.value.isEmpty())
        assertEquals("name", form.validate())
        assertEquals("required", form.errors.value["name"])
        form.update("initial")
        assertTrue(form.errors.value.isEmpty())
        assertFalse(form.isDirty.value)
        form.reset()
        assertFalse(form.hasSubmitted.value)
    }

    /** 保存期间忽略修改和重复提交，重置使用服务端返回值。 */
    @Test
    fun locksSnapshotUntilSuccess() = runBlocking {
        val form = session()
        val gate = CompletableDeferred<Unit>()
        form.update(" new ")
        val done = CompletableDeferred<Unit>()
        assertNull(form.submit(this, {
            gate.await()
            it.trim()
        }) {
            it.getOrThrow()
            done.complete(Unit)
        })
        assertTrue(form.isSubmitting.value)
        form.submit(this, { fail("重复提交") }) { fail("重复回调") }
        form.update("other")
        form.reset()
        assertEquals(" new ", form.value.value)
        gate.complete(Unit)
        done.await()
        assertFalse(form.isSubmitting.value)
        assertFalse(form.isDirty.value)
        form.update("other")
        form.reset()
        assertEquals("new", form.value.value)
    }

    /** 校验失败不调用保存，业务失败保留草稿，重试后更新基准。 */
    @Test
    fun retriesAfterFailure() = runBlocking {
        val form = session()
        form.update("")
        assertEquals("name", form.submit(this, { fail("无效提交") }) { fail("无效回调") })
        form.update("draft")
        form.submit(this, { error("failed") }) { assertTrue(it.isFailure) }
        assertEquals("draft", form.value.value)
        assertTrue(form.isDirty.value)
        form.submit(this, { it }) { assertTrue(it.isSuccess) }
        assertFalse(form.isDirty.value)
    }

    /** 子草稿独立于父表单，取消与校验失败均不回填。 */
    @Test
    fun appliesOnlyValidatedChild() {
        val parent = session()
        val cancelled = session()
        cancelled.update("ignored")
        val child = session()
        child.update("")
        assertEquals("name", child.confirm(parent::update))
        assertFalse(parent.isDirty.value)
        child.update("accepted")
        assertNull(child.confirm(parent::update))
        assertEquals("accepted", parent.value.value)
        parent.reset()
        assertEquals("initial", parent.value.value)
    }

    /** 协程取消时释放提交锁，保留编辑内容。 */
    @Test
    fun cancellationReleasesLock() = runBlocking {
        val form = session()
        form.update("draft")
        val started = CompletableDeferred<Unit>()
        val job = launch {
            form.submit(this, {
                started.complete(Unit)
                awaitCancellation()
            }) { fail("取消不反馈") }
        }
        started.await()
        job.cancelAndJoin()
        assertFalse(form.isSubmitting.value)
        assertEquals("draft", form.value.value)
        form.reset()
        assertEquals("initial", form.value.value)
    }

    /** 放弃与重置确认互斥，取消和确认后都会清除待确认状态。 */
    @Test
    fun tracksConfirmationState() {
        val form = session()
        form.requestDiscard()
        assertEquals(FormConfirmation.Discard, form.confirmation.value)
        form.dismissConfirmation()
        assertEquals(FormConfirmation.None, form.confirmation.value)
        form.requestDiscard()
        assertTrue(form.confirmDiscard())
        assertEquals(FormConfirmation.None, form.confirmation.value)
        assertFalse(form.confirmDiscard())
        form.requestReset()
        assertEquals(FormConfirmation.Reset, form.confirmation.value)
        assertTrue(form.confirmReset())
        assertEquals(FormConfirmation.None, form.confirmation.value)
        assertFalse(form.confirmReset())
    }
}
