package com.joker.defthand.core.base.form

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 按展示顺序返回校验错误。键可用枚举或动态行标识，错误值由调用方定义。
 * @param T 不可变草稿
 * @param K 字段标识
 * @param E 单个字段或分组的错误
 */
fun interface FormValidator<T, K : Any, E> {
    /**
     * @param value 当前草稿
     * @return 按页面顺序排列的失败项，空集合表示通过
     */
    fun validate(value: T): Map<K, E>
}

/**
 * 单次编辑会话，所有写操作在主线程串行执行。草稿和嵌套集合均采用不可变更新。
 * @param initial 初始数据
 * @param validator 业务校验器
 */
class FormController<T, K : Any, E>(
    initial: T,
    private val validator: FormValidator<T, K, E>,
) {
    /** 最近加载或保存成功的数据。 */
    private var baseline = initial
    /** 编辑副本。 */
    private val draft = MutableStateFlow(initial)
    /** 可观察的只读草稿。 */
    val value = draft.asStateFlow()
    /** 校验失败项。 */
    private val issues = MutableStateFlow<Map<K, E>>(emptyMap())
    /** 供字段绑定的错误。 */
    val errors = issues.asStateFlow()
    /** 首次校验后随输入更新错误。 */
    private val attempted = MutableStateFlow(false)
    /** 是否触发过校验。 */
    val hasSubmitted = attempted.asStateFlow()
    /** 提交锁覆盖整个异步保存过程。 */
    private val pending = MutableStateFlow(false)
    /** 供界面禁用编辑和重复操作。 */
    val isSubmitting = pending.asStateFlow()
    /** 草稿与基准的差异。 */
    private val changed = MutableStateFlow(false)
    /** 返回时是否存在未保存的编辑。 */
    val isDirty = changed.asStateFlow()
    /** 当前等待确认的重置或放弃操作。 */
    private val confirmationState = MutableStateFlow(FormConfirmation.None)
    /** 供页面渲染确认操作的只读状态。 */
    val confirmation = confirmationState.asStateFlow()

    /** 请求进入放弃修改确认；提交期间忽略。 */
    fun requestDiscard() {
        if (!pending.value) confirmationState.value = FormConfirmation.Discard
    }

    /** 请求进入重置确认；提交期间忽略。 */
    fun requestReset() {
        if (!pending.value) confirmationState.value = FormConfirmation.Reset
    }

    /** 关闭当前确认。 */
    fun dismissConfirmation() {
        confirmationState.value = FormConfirmation.None
    }

    /** @return 是否确认了放弃修改，调用方负责执行退出 */
    fun confirmDiscard(): Boolean {
        if (pending.value || confirmationState.value != FormConfirmation.Discard) return false
        confirmationState.value = FormConfirmation.None
        return true
    }

    /** @return 是否确认了重置，调用方负责恢复保存基准 */
    fun confirmReset(): Boolean {
        if (pending.value || confirmationState.value != FormConfirmation.Reset) return false
        confirmationState.value = FormConfirmation.None
        return true
    }

    /**
     * 更新草稿并复验关联字段。
     * @param value 新草稿
     */
    fun update(value: T) {
        if (pending.value) return
        draft.value = value
        changed.value = value != baseline
        if (attempted.value) validate()
    }

    /** @return 首个错误标识，校验通过时返回空值 */
    fun validate(): K? {
        attempted.value = true
        val result = validator.validate(draft.value)
        issues.value = result
        return result.keys.firstOrNull()
    }

    /**
     * 校验局部草稿，仅在通过时回填父表单。
     * @param apply 回填操作
     * @return 首个错误字段，回填成功时为空
     */
    fun confirm(apply: (T) -> Unit): K? {
        validate()?.let { return it }
        apply(draft.value)
        return null
    }

    /** 恢复最近的保存基准并清空校验提示。 */
    fun reset() {
        confirmationState.value = FormConfirmation.None
        if (!pending.value) load(baseline)
    }

    /**
     * 初始化编辑对象，加载结果同时作为重置基准。
     * @param value 从数据源加载的值
     */
    fun load(value: T) {
        if (pending.value) return
        confirmationState.value = FormConfirmation.None
        baseline = value
        draft.value = value
        changed.value = false
        attempted.value = false
        issues.value = emptyMap()
    }

    /**
     * 同步校验并锁定快照，只有成功返回的数据才能覆盖基准。
     * @param scope 所属页面或弹层的协程作用域
     * @param persist 保存快照并返回实际保存值
     * @param onResult 保存结束后的反馈
     * @return 首个错误字段，已开始提交或重复点击时为空
     */
    fun submit(scope: CoroutineScope, persist: suspend (T) -> T, onResult: (Result<T>) -> Unit): K? {
        if (pending.value) return null
        validate()?.let { return it }
        val snapshot = draft.value
        pending.value = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val result = try {
                ensureActive()
                val saved = persist(snapshot)
                ensureActive()
                Result.success(saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                // 保留原始草稿，交由业务层决定失败提示。
                Result.failure(error)
            } finally {
                pending.value = false
            }
            result.onSuccess(::load)
            onResult(result)
        }
        return null
    }
}
