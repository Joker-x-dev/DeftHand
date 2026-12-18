package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.ImageGenSettings
import com.joker.defthand.feature.ai.api.repository.ImageGenSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * AI 生图设置状态持有者。
 *
 * 进程级单例，水合后提供运行期与工具目录共用的启用状态；设置页保存成功后发布新值。
 *
 * @param repository 生图设置仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class AiImageGenSettingsState @Inject constructor(
    private val repository: ImageGenSettingsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {
    /** 进程内生效设置的可变状态源。 */
    private val _settings = MutableStateFlow(ImageGenSettings())

    /** 对外暴露的只读生图设置。 */
    val settings: StateFlow<ImageGenSettings> = _settings.asStateFlow()

    /** 首次设置水合完成信号。 */
    private val loadedSignal = CompletableDeferred<Unit>()

    init {
        applicationScope.launch {
            runCatching { repository.settings() }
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
     * 重新读取已保存设置并发布到内存状态。
     *
     * @author Joker.X
     */
    suspend fun reload() {
        runCatching { repository.settings() }.onSuccess { settings -> _settings.value = settings.normalized() }
    }

    /**
     * 保存设置并发布到内存状态。
     *
     * @param settings 新设置
     * @return 写入结果
     * @author Joker.X
     */
    suspend fun save(settings: ImageGenSettings): Result<Unit> {
        val normalized = settings.normalized()
        val result = repository.save(normalized)
        if (result.isSuccess) _settings.value = normalized
        return result
    }
}