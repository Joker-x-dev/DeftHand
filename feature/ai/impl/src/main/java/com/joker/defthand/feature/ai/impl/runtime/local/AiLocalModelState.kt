package com.joker.defthand.feature.ai.impl.runtime.local

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 端侧模型初始化状态。
 *
 * 参考 Google AI Edge Gallery 的模型初始化状态机：模型首次加载（预热或首个任务）时进入
 * [Initializing]，加载完成进入 [Ready]，失败进入 [Failed]。
 *
 * @author Joker.X
 */
sealed interface LocalModelInitStatus {

    /** 未初始化或无端侧模型。 */
    data object Idle : LocalModelInitStatus

    /** 正在初始化（加载引擎）。 */
    data object Initializing : LocalModelInitStatus

    /** 已就绪。 */
    data object Ready : LocalModelInitStatus

    /**
     * 初始化失败。
     *
     * @param message 失败原因
     */
    data class Failed(val message: String) : LocalModelInitStatus
}

/**
 * 端侧模型初始化状态持有者。
 *
 * 进程级单例：引擎加载发生在后台（预热或任务中），UI 需要读取同一份状态展示「正在初始化模型」。
 *
 * @author Joker.X
 */
object AiLocalModelState {

    /** 可变状态源。 */
    private val _status = MutableStateFlow<LocalModelInitStatus>(LocalModelInitStatus.Idle)

    /** 对外暴露的只读状态。 */
    val status: StateFlow<LocalModelInitStatus> = _status.asStateFlow()

    /**
     * 置为初始化中。
     *
     * @author Joker.X
     */
    fun setInitializing() {
        _status.value = LocalModelInitStatus.Initializing
    }

    /**
     * 置为已就绪。
     *
     * @author Joker.X
     */
    fun setReady() {
        _status.value = LocalModelInitStatus.Ready
    }

    /**
     * 置为初始化失败。
     *
     * @param message 失败原因
     * @author Joker.X
     */
    fun setFailed(message: String) {
        _status.value = LocalModelInitStatus.Failed(message)
    }

    /**
     * 重置为空闲。
     *
     * @author Joker.X
     */
    fun reset() {
        _status.value = LocalModelInitStatus.Idle
    }
}