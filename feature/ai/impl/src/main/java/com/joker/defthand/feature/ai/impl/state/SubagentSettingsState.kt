package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.model.subagent.SubagentSettings
import com.joker.defthand.feature.ai.api.repository.SubagentSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 子智能体设置状态持有者。
 *
 * 进程级单例，供设置页与子智能体执行器共享；水合在首次注入时异步完成，写入先更新内存再持久化，
 * 读取失败或内容损坏时保留默认设置。
 *
 * @param repository 子智能体设置仓库
 * @param applicationScope 应用级协程作用域
 */
@Singleton
internal class SubagentSettingsState @Inject constructor(
    private val repository: SubagentSettingsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 设置可变状态源。 */
    private val _settings = MutableStateFlow(SubagentSettings())

    /** 对外暴露的子智能体设置。 */
    val settings: StateFlow<SubagentSettings> = _settings.asStateFlow()

    /** 首次水合完成信号，携带读取结果。 */
    private val hydrated = CompletableDeferred<Result<Unit>>()

    init {
        applicationScope.launch {
            val result = runCatching { repository.getSettings() }
                .onSuccess { loaded -> _settings.value = loaded.normalized() }
                .map { }
            hydrated.complete(result)
        }
    }

    /**
     * 等待首次水合完成。
     */
    suspend fun awaitLoaded(): Result<Unit> = hydrated.await()

    /**
     * 重新读取持久化设置。
     *
     * 用于首次读取失败后的重试；读取成功时切换内存状态，失败时保留当前值。
     *
     * @return 读取结果
     */
    suspend fun reload(): Result<Unit> = runCatching { repository.getSettings() }
        .onSuccess { loaded -> _settings.value = loaded.normalized() }
        .map { }

    /**
     * 更新设置并持久化。
     *
     * @param transform 设置变换
     */
    fun update(transform: (SubagentSettings) -> SubagentSettings) {
        _settings.update { current -> transform(current).normalized() }
        val latest = _settings.value
        applicationScope.launch { repository.saveSettings(latest) }
    }
}
