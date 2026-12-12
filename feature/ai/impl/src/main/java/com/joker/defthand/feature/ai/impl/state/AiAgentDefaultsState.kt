package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.repository.AiAgentDefaultsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * AI 新建配置默认值状态持有者。
 *
 * 进程级单例，供 AI 设置页与供应商表单页共享：设置页读写默认值，表单页在新建配置时读取默认值。
 * 持久化统一经 [AiAgentDefaultsRepository]，水合在首次注入时异步完成；水合完成前对外暴露字段默认值，
 * 与供应商配置的默认取值一致。
 *
 * @param aiAgentDefaultsRepository 新建配置默认值仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class AiAgentDefaultsState @Inject constructor(
    private val aiAgentDefaultsRepository: AiAgentDefaultsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 深度思考默认开关可变状态源。 */
    private val _thinkingEnabled = MutableStateFlow(DEFAULT_THINKING_ENABLED)

    /** 对外暴露的深度思考默认开关。 */
    val thinkingEnabled: StateFlow<Boolean> = _thinkingEnabled.asStateFlow()

    /** 自动压缩默认开关可变状态源。 */
    private val _autoCompactionEnabled = MutableStateFlow(DEFAULT_AUTO_COMPACTION_ENABLED)

    /** 对外暴露的自动压缩默认开关。 */
    val autoCompactionEnabled: StateFlow<Boolean> = _autoCompactionEnabled.asStateFlow()

    /** 操作截图开关可变状态源。 */
    private val _recordScreenshots = MutableStateFlow(DEFAULT_RECORD_SCREENSHOTS)

    /** 对外暴露的操作截图开关。 */
    val recordScreenshots: StateFlow<Boolean> = _recordScreenshots.asStateFlow()

    /** 水合任务，供需要默认值的调用方等待首次读取完成。 */
    private var hydrateJob: Job? = null

    init {
        hydrateJob = applicationScope.launch { hydrate() }
    }

    /**
     * 等待默认值水合完成。
     *
     * 新建配置需要同步取得默认值时调用；持久化读取失败时保持字段默认值，不阻塞页面。
     *
     * @author Joker.X
     */
    suspend fun awaitHydrated() {
        hydrateJob?.join()
    }

    /**
     * 更新深度思考默认开关。
     *
     * @param value 新建配置默认是否启用思考
     * @author Joker.X
     */
    fun updateThinkingEnabled(value: Boolean) {
        _thinkingEnabled.value = value
        applicationScope.launch { aiAgentDefaultsRepository.saveThinkingEnabled(value) }
    }

    /**
     * 更新自动压缩默认开关。
     *
     * @param value 新建配置默认是否启用自动压缩
     * @author Joker.X
     */
    fun updateAutoCompactionEnabled(value: Boolean) {
        _autoCompactionEnabled.value = value
        applicationScope.launch { aiAgentDefaultsRepository.saveAutoCompactionEnabled(value) }
    }

    /**
     * 更新操作截图开关。
     *
     * @param value 是否在每次工具执行后保存截图
     * @author Joker.X
     */
    fun updateRecordScreenshots(value: Boolean) {
        _recordScreenshots.value = value
        applicationScope.launch { aiAgentDefaultsRepository.saveRecordScreenshots(value) }
    }

    /**
     * 从仓库水合两个默认值。
     *
     * 两个开关相互独立，单个读取失败不影响另一个；失败时保留字段默认值。
     *
     * @author Joker.X
     */
    private suspend fun hydrate() {
        runCatching { aiAgentDefaultsRepository.getThinkingEnabled() }
            .onSuccess { value -> _thinkingEnabled.value = value }
        runCatching { aiAgentDefaultsRepository.getAutoCompactionEnabled() }
            .onSuccess { value -> _autoCompactionEnabled.value = value }
        runCatching { aiAgentDefaultsRepository.getRecordScreenshots() }
            .onSuccess { value -> _recordScreenshots.value = value }
    }

    private companion object {

        /** 深度思考默认值，与供应商配置字段默认值一致。 */
        const val DEFAULT_THINKING_ENABLED = false

        /** 自动压缩默认值，与供应商配置字段默认值一致。 */
        const val DEFAULT_AUTO_COMPACTION_ENABLED = true

        /** 操作截图默认值：默认记录。 */
        const val DEFAULT_RECORD_SCREENSHOTS = true
    }
}
