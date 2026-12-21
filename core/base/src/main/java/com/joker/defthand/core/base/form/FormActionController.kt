package com.joker.defthand.core.base.form

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 表单独占操作标识，由业务枚举区分同页入口。 */
interface FormActionKey {
    /** 只有一个操作时的默认标识。 */
    object Default : FormActionKey
}

/**
 * 主线程表单任务控制器，供基类与组合式表单共用。
 * @param scope 页面生命周期
 * @param blocked 提交或确认期间拒绝启动
 */
class FormActionController(
    private val scope: CoroutineScope,
    private val blocked: () -> Boolean,
) {
    /** 持有当前任务的协程。 */
    private var owner: Job? = null
    /** 同步释放外部会话的回调。 */
    private var stop: (() -> Unit)? = null
    /** 操作入口标识。 */
    private val current = MutableStateFlow<FormActionKey?>(null)
    /** 独占状态。 */
    private val busy = MutableStateFlow(false)
    /** 当前操作，仅对应入口显示进度。 */
    val active = current.asStateFlow()
    /** 任一操作运行时锁定草稿。 */
    val running = busy.asStateFlow()

    /**
     * @param key 操作入口
     * @param onCancel 仅停止当前任务持有的外部会话
     * @param action 持续到请求或会话结束的任务
     */
    fun start(
        key: FormActionKey = FormActionKey.Default,
        onCancel: (() -> Unit)? = null,
        action: suspend () -> Unit,
    ) {
        if (owner != null || blocked()) return
        val task = scope.launch(start = CoroutineStart.LAZY) {
            try {
                action()
            } finally {
                // 旧任务收尾时新任务可能已开始。
                if (owner === coroutineContext[Job]) {
                    try {
                        if (coroutineContext[Job]?.isCancelled == true) stop?.invoke()
                    } finally {
                        release()
                    }
                }
            }
        }
        owner = task
        stop = onCancel
        current.value = key
        busy.value = true
        if (!task.start() && owner === task) release()
    }

    /** 取消当前任务，先通知外部控制器再允许重入。 */
    fun cancel() {
        val task = owner ?: return
        val cancelSession = stop
        try {
            cancelSession?.invoke()
        } finally {
            if (owner === task) release()
            task.cancel()
        }
    }

    /** 清理操作归属与互斥状态。 */
    private fun release() {
        stop = null
        owner = null
        current.value = null
        busy.value = false
    }
}
