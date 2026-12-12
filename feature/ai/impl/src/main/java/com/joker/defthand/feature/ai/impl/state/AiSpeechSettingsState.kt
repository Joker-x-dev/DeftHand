package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiSpeechSettings
import com.joker.defthand.feature.ai.api.repository.AiSpeechSettingsRepository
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
 * 语音设置状态持有者。
 *
 * 进程级单例，供语音设置页、消息朗读控制器与自动朗读逻辑共享。水合在首次注入时异步完成，
 * 写入先更新内存再持久化，读取失败时保留默认设置。
 *
 * @param speechSettingsRepository 语音设置仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class AiSpeechSettingsState @Inject constructor(
    private val speechSettingsRepository: AiSpeechSettingsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 语音设置可变状态源。 */
    private val _settings = MutableStateFlow(AiSpeechSettings())

    /** 对外暴露的语音设置。 */
    val settings: StateFlow<AiSpeechSettings> = _settings.asStateFlow()

    /** 首次水合完成信号。 */
    private val loadedSignal = CompletableDeferred<Unit>()

    init {
        applicationScope.launch {
            runCatching { speechSettingsRepository.getSettings() }
                .onSuccess { settings -> _settings.value = settings.normalized() }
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
     * 更新语音设置。
     *
     * @param transform 设置变换
     * @author Joker.X
     */
    fun update(transform: (AiSpeechSettings) -> AiSpeechSettings) {
        _settings.update { settings -> transform(settings).normalized() }
        val latest = _settings.value
        applicationScope.launch { speechSettingsRepository.saveSettings(latest) }
    }
}
