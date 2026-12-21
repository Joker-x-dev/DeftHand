package com.joker.defthand.feature.voicecontrol.impl.runtime.protocol

/**
 * 可取消的定时任务句柄。
 * @author Joker.X
 */
internal fun interface SkydiveCancellable {
    /** 取消任务，重复取消无副作用。 */
    fun cancel()
}

/**
 * 协议计时与延时调度接口，便于测试注入虚拟时间。
 * @author Joker.X
 */
internal interface SkydiveScheduler {
    /**
     * 读取当前毫秒时间。
     * @return 当前时间戳
     */
    fun now(): Long

    /**
     * 在指定延迟后执行任务。
     * @param delayMs 延迟毫秒数
     * @param task 到期任务
     * @return 可取消句柄
     */
    fun schedule(delayMs: Long, task: () -> Unit): SkydiveCancellable
}
