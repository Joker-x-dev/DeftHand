package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.feature.rule.api.model.TopActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/** 独立界面调试只向当前订阅者发送窗口信息，不修改规则上下文或界面日志。 */
internal object ActivityInspection {
    /** 仅保留订阅者来不及消费的最新事件，不向新窗口回放旧页面。 */
    private val updates = MutableSharedFlow<TopActivity>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    /**
     * 分发已校验的界面信息。
     * @param activity 当前窗口所属页面
     */
    fun publish(activity: TopActivity) {
        updates.tryEmit(activity)
    }

    /**
     * 模式切换时取消旧订阅，独立调试等待新的窗口事件。
     * @param enabled 规则模式是否运行
     * @param connected 是否存在已连接的事件来源
     * @param runtime 规则引擎跟踪的顶层界面
     * @return 当前模式的界面信息
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(
        enabled: Flow<Boolean>,
        connected: Flow<Boolean>,
        runtime: Flow<TopActivity>,
    ): Flow<TopActivity> = combine(enabled, connected) { running, available ->
        if (available) running else null
    }.distinctUntilChanged().flatMapLatest { running ->
        when (running) {
            null -> flowOf(TopActivity())
            true -> runtime
            false -> updates.onStart { emit(TopActivity()) }
        }
    }.distinctUntilChanged()
}
