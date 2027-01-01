package com.joker.defthand.core.permission

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 权限面板的独占会话。旧面板隐藏结束后才允许新请求占用宿主。
 * @param hide 隐藏当前面板
 */
internal class PermissionSessions(private val hide: () -> Unit) {
    /** 包括正在隐藏的面板，防止旧请求关闭新面板。 */
    private val occupied = AtomicBoolean()

    /**
     * 申请面板，冲突时立即通知调用方取消。
     * @param onResult 原操作的授权结果回调
     * @return 独占会话，冲突时为空
     */
    fun open(onResult: (Boolean) -> Unit): Session? {
        if (occupied.compareAndSet(false, true)) return Session(onResult)
        onResult(false)
        return null
    }

    /**
     * 单次面板展示的回调所有权。
     * @param onResult 原操作的授权结果回调
     */
    inner class Session internal constructor(private val onResult: (Boolean) -> Unit) {
        /** 取消、放行、页面交接只能有一个成功。 */
        private val closed = AtomicBoolean()

        /**
         * 先标记关闭以忽略隐藏过程中重入的取消事件。
         * @return 是否由本次调用关闭面板
         */
        private fun close(): Boolean {
            if (!closed.compareAndSet(false, true)) return false
            try {
                hide()
            } finally {
                occupied.set(false)
            }
            return true
        }

        /**
         * 交付授权结果，允许回调同步申请下一次授权。
         * @param granted 能力是否满足
         */
        fun finish(granted: Boolean) {
            if (close()) onResult(granted)
        }

        /**
         * 将复检交给目标页面，重复返回和旧面板的迟到事件均无效。
         * @param target 目标页面的待领取动作
         * @param recheck 返回时重新校验原需求
         * @param navigate 打开目标页面
         */
        fun transfer(
            target: AtomicReference<(() -> Unit)?>,
            recheck: () -> Unit,
            navigate: () -> Unit,
        ) {
            if (!close()) return
            val returned = AtomicBoolean()
            if (!target.compareAndSet(null) { if (returned.compareAndSet(false, true)) recheck() }) {
                onResult(false)
                return
            }
            navigate()
        }
    }
}
