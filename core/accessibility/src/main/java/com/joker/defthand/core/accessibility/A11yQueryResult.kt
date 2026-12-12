package com.joker.defthand.core.accessibility

/**
 * 无障碍查询结果。
 *
 * 无障碍节点与窗口读取走系统 Binder，结果可能晚于调用方等待的时间；查询结果按完成状态建模，
 * 调用方据此区分「查询完成但没有节点」与「查询未完成」，不用可空值承载失败原因。
 *
 * @param T 查询结果类型
 * @author Joker.X
 */
sealed interface A11yQueryResult<out T> {

    /**
     * 查询已完成。
     *
     * @param value 查询结果
     * @author Joker.X
     */
    data class Completed<T>(val value: T) : A11yQueryResult<T>

    /**
     * 查询体抛出异常。
     *
     * @param error 查询体抛出的异常
     * @author Joker.X
     */
    data class Failed(val error: Throwable) : A11yQueryResult<Nothing>

    /** 已有查询占用通道，本次查询未执行。 */
    data object Busy : A11yQueryResult<Nothing>

    /** 查询在超时时间内未完成，本次查询结果作废。 */
    data object TimedOut : A11yQueryResult<Nothing>

    /** 无障碍通道未连接，或查询期间通道已重建，本次查询结果作废。 */
    data object Closed : A11yQueryResult<Nothing>
}
