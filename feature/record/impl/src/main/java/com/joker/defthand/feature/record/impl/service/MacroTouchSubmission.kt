package com.joker.defthand.feature.record.impl.service

import kotlinx.coroutines.CancellationException

/**
 * 记录一次宏触摸的最终提交结果，已尝试的手势禁止重复注入。
 *
 * @param inject 逐事件注入，未取得输入服务时返回 null
 * @param fallback 无输入服务时复检权限并提交直线手势
 * @param report 当前连接的结果回调，取消操作不覆盖最近一次完成记录
 * @throws IllegalStateException 触摸未完整送达
 */
internal suspend fun submitMacroTouch(
    inject: suspend () -> Boolean?,
    fallback: suspend () -> Boolean,
    report: (Boolean) -> Unit,
) {
    val accepted = try {
        inject() ?: fallback()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        report(false)
        throw error
    }
    report(accepted)
    check(accepted) { "触摸事件未完整送达" }
}
