package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.repository.AiReplySuggestionSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * AI 推荐回复设置状态持有者。
 *
 * 进程级单例，供设置页与对话页共享；水合在首次注入时异步完成，写入先更新内存再持久化，
 * 读取失败时保留默认值（开启），避免设置异常导致推荐入口整体消失。
 *
 * @param settingsRepository 推荐回复设置仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class AiReplySuggestionSettingsState @Inject constructor(
    private val settingsRepository: AiReplySuggestionSettingsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 推荐回复开关可变状态源。 */
    private val enabledInternal = MutableStateFlow(true)

    /** 对外暴露的推荐回复开关，默认开启。 */
    val enabled: StateFlow<Boolean> = enabledInternal.asStateFlow()

    /** 首次水合完成信号。 */
    private val loadedSignal = CompletableDeferred<Unit>()

    init {
        applicationScope.launch {
            runCatching { settingsRepository.getEnabled() }
                .onSuccess { value -> enabledInternal.value = value }
            loadedSignal.complete(Unit)
        }
    }

    /**
     * 等待首次水合完成。
     *
     * @author Joker.X
     */
    suspend fun awaitLoaded() {
        loadedSignal.await()
    }

    /**
     * 更新推荐回复开关。
     *
     * 关闭后不再发起推荐生成请求，界面也不再展示推荐入口。
     *
     * @param value 是否启用推荐回复
     * @author Joker.X
     */
    fun updateEnabled(value: Boolean) {
        enabledInternal.value = value
        applicationScope.launch { runCatching { settingsRepository.saveEnabled(value) } }
    }
}
