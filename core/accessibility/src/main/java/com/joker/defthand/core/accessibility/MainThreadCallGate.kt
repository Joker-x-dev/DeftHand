package com.joker.defthand.core.accessibility

import kotlinx.atomicfu.atomic

/**
 * 主线程调用闸门。
 *
 * 主线程同步调用带超时返回后，已排入主线程队列但尚未开始的动作仍可能迟到执行；
 * 闸门在动作开始前抢占执行权，超时方据此区分「动作未开始」与「动作可能已生效」，
 * 避免调用方按失败重放产生副作用的动作。
 *
 * @author Joker.X
 */
class MainThreadCallGate {

    /** 调用状态。 */
    enum class State {

        /** 已排入主线程队列但尚未开始。 */
        PENDING,

        /** 已在主线程执行。 */
        RUNNING,

        /** 已执行完成。 */
        FINISHED,

        /** 超时方撤销，动作不得再开始。 */
        CANCELLED,
    }

    /** 当前调用状态。 */
    private val state = atomic(State.PENDING)

    /**
     * 抢占执行权。
     *
     * @return 成功从 [State.PENDING] 迁移到 [State.RUNNING] 时为 true
     * @author Joker.X
     */
    fun tryStart(): Boolean = state.compareAndSet(State.PENDING, State.RUNNING)

    /**
     * 标记动作执行完成。
     *
     * @author Joker.X
     */
    fun finish() {
        state.compareAndSet(State.RUNNING, State.FINISHED)
    }

    /**
     * 在动作开始前撤销调用。
     *
     * @return 成功从 [State.PENDING] 迁移到 [State.CANCELLED] 时为 true
     * @author Joker.X
     */
    fun cancelIfPending(): Boolean = state.compareAndSet(State.PENDING, State.CANCELLED)

    /**
     * 读取当前状态。
     *
     * @return 当前调用状态
     * @author Joker.X
     */
    fun currentState(): State = state.value
}
