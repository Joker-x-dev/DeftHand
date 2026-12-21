package com.joker.defthand.core.base.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormActionController
import com.joker.defthand.core.base.form.FormActionKey
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.core.base.form.FormValidator
import com.joker.defthand.core.navigation.navigateBack
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

/**
 * 整页和复杂弹层的表单基类，业务层负责数据来源、保存及结果反馈。
 * @param initial 默认草稿
 * @param validator 字段校验器
 */
abstract class BaseFormViewModel<T, K : Any, E>(
    initial: T,
    validator: FormValidator<T, K, E>,
) : BaseViewModel() {
    /** 当前页面的编辑会话。 */
    protected val form = FormController(initial, validator)
    /** 表单草稿。 */
    val draft = form.value
    /** 首次提交标记。 */
    val checking = form.hasSubmitted
    /** 字段错误。 */
    val errors = form.errors
    /** 保存期间的交互锁。 */
    val saving = form.isSubmitting
    /** 未保存修改标记。 */
    val isDirty = form.isDirty

    /** 对外暴露的确认操作状态。 */
    val confirmation = form.confirmation

    /** 多个辅助入口共用一个任务所有者。 */
    private val actions = FormActionController(viewModelScope) {
        saving.value || confirmation.value != FormConfirmation.None
    }
    /** 当前运行的操作标识。 */
    val activeAction = actions.active
    /** 任一辅助任务运行期间禁止提交。 */
    val actionRunning = actions.running

    /**
     * @param key 操作入口
     * @param action 可取消的单次操作
     */
    protected fun launchFormAction(key: FormActionKey = FormActionKey.Default, action: suspend () -> Unit) =
        actions.start(key, action = action)

    /**
     * 仅接管本页成功启动的会话，启动返回时控制器须已发布运行状态。
     * @param key 操作入口
     * @param state 控制器的实时状态
     * @param active 是否仍处于运行阶段
     * @param start 成功取得会话所有权时返回真
     * @param stop 终止当前会话
     */
    protected fun <S> launchExternalFormAction(
        state: StateFlow<S>,
        active: (S) -> Boolean,
        start: suspend () -> Boolean,
        stop: () -> Unit,
        key: FormActionKey = FormActionKey.Default,
    ) {
        var owned = false
        actions.start(key, onCancel = {
            if (owned && active(state.value)) stop()
        }) {
            owned = start()
            if (owned) state.first { !active(it) }
        }
    }

    /** 取消辅助操作，保留草稿。 */
    fun cancelFormAction() = actions.cancel()

    /** 页面是否存在需要确认的未保存内容。 */
    protected open val hasUnsavedChanges: Boolean
        get() = isDirty.value

    /** 请求返回；存在未保存修改时进入放弃确认，否则直接退出。 */
    open fun requestBack() {
        if (saving.value || confirmation.value != FormConfirmation.None) return
        cancelFormAction()
        if (hasUnsavedChanges) {
            form.requestDiscard()
        } else {
            onExit()
        }
    }

    /** 请求重置；提交期间忽略。 */
    open fun requestReset() {
        if (saving.value || confirmation.value != FormConfirmation.None) return
        if (!actionRunning.value) form.requestReset()
    }

    /** 关闭当前确认框。 */
    fun dismissConfirmation() {
        form.dismissConfirmation()
    }

    /** 确认放弃修改并退出编辑页。 */
    fun confirmDiscard() {
        if (saving.value) return
        if (form.confirmDiscard()) onExit()
    }

    /** 确认重置表单。 */
    fun confirmReset() {
        if (saving.value) return
        if (form.confirmReset()) restore()
    }

    /** 退出编辑页，默认返回上一页。 */
    protected open fun onExit() {
        navigateBack()
    }

    /** 恢复最近成功保存的数据。 */
    open fun restore() = form.reset()

    /** @return 首个错误字段，成功发起保存或重复操作时为空 */
    fun save(): K? = if (actionRunning.value) null else form.submit(viewModelScope, ::persist, ::onResult)

    /**
     * @param snapshot 校验通过的不可变草稿
     * @return 实际保存的数据，保存失败时抛出业务异常
     */
    protected abstract suspend fun persist(snapshot: T): T

    /**
     * 处理保存反馈或导航。
     * @param result 保存结果，取消协程时不触发
     */
    protected abstract fun onResult(result: Result<T>)
}
