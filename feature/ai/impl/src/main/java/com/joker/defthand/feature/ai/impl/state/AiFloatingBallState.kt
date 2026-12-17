package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.AiFloatingBallPosition
import com.joker.defthand.feature.ai.api.repository.AiFloatingBallRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 悬浮球开关与停靠位置状态持有者。
 *
 * 进程级单例，供 AI 设置页与悬浮球覆盖层共享。写入先更新内存，初始化读取与持久化由单消费者
 * 顺序执行；初始化完成前的用户更新优先于晚到的存储读取。读取失败时保留默认值，覆盖层不因
 * 存储异常而无法收起。
 *
 * @param repository 悬浮球仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class AiFloatingBallState @Inject constructor(
    private val repository: AiFloatingBallRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 悬浮球开关可变状态源，默认关闭。 */
    private val _enabled = MutableStateFlow(false)

    /** 对外暴露的悬浮球开关。 */
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** 悬浮球停靠位置可变状态源。 */
    private val _position = MutableStateFlow(AiFloatingBallPosition())

    /** 对外暴露的悬浮球停靠位置。 */
    val position: StateFlow<AiFloatingBallPosition> = _position.asStateFlow()

    /** 序列化存储任务与初始化读取的单消费者队列。 */
    private val commands = Channel<Command>(Channel.UNLIMITED)

    /** 保护本地更新标记与初始化结果写入的互斥锁。 */
    private val lock = Any()

    /** 初始化完成前用户是否已更新开关。 */
    private var enabledEdited = false

    /** 初始化完成前用户是否已更新位置。 */
    private var positionEdited = false

    init {
        commands.trySend(Command.Hydrate)
        applicationScope.launch {
            // 单协程按排队顺序执行：先读取，再依次持久化用户更新，避免异步写入相互覆盖。
            for (command in commands) {
                when (command) {
                    Command.Hydrate -> hydrate()
                    is Command.SaveEnabled -> runCatching { repository.saveEnabled(command.value) }
                    is Command.SavePosition -> runCatching { repository.savePosition(command.value) }
                }
            }
        }
    }

    /** 读取持久化值，并且只写入初始化期间尚未被用户更新的字段。 */
    private suspend fun hydrate() {
        val savedEnabled = runCatching { repository.getEnabled() }.getOrNull()
        val savedPosition = runCatching { repository.getPosition() }.getOrNull()
        synchronized(lock) {
            if (savedEnabled != null && !enabledEdited) _enabled.value = savedEnabled
            if (savedPosition != null && !positionEdited) _position.value = savedPosition.normalized()
        }
    }

    /**
     * 更新悬浮球开关并持久化。
     *
     * @param value 是否启用悬浮球
     */
    fun updateEnabled(value: Boolean) {
        synchronized(lock) {
            enabledEdited = true
            _enabled.value = value
        }
        commands.trySend(Command.SaveEnabled(value))
    }

    /**
     * 更新悬浮球停靠位置并持久化。
     *
     * @param value 新的停靠位置
     */
    fun updatePosition(value: AiFloatingBallPosition) {
        val normalized = value.normalized()
        synchronized(lock) {
            positionEdited = true
            _position.value = normalized
        }
        commands.trySend(Command.SavePosition(normalized))
    }

    /** 状态存储命令。 */
    private sealed interface Command {

        /** 首次读取持久化状态。 */
        data object Hydrate : Command

        /** 持久化悬浮球开关。 */
        data class SaveEnabled(val value: Boolean) : Command

        /** 持久化悬浮球停靠位置。 */
        data class SavePosition(val value: AiFloatingBallPosition) : Command
    }
}
