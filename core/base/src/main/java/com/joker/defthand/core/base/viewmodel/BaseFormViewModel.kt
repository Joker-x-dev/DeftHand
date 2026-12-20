package com.joker.defthand.core.base.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.form.FormController
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.base.form.FormValidator
import com.joker.defthand.core.navigation.navigateBack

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

    /** 页面是否存在需要确认的未保存内容。 */
    protected open val hasUnsavedChanges: Boolean
        get() = isDirty.value

    /** 请求返回；存在未保存修改时进入放弃确认，否则直接退出。 */
    open fun requestBack() {
        if (saving.value || confirmation.value != FormConfirmation.None) return
        if (hasUnsavedChanges) {
            form.requestDiscard()
        } else {
            onExit()
        }
    }

    /** 请求重置；提交期间忽略。 */
    open fun requestReset() {
        if (saving.value || confirmation.value != FormConfirmation.None) return
        form.requestReset()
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
    fun save(): K? = form.submit(viewModelScope, ::persist, ::onResult)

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
