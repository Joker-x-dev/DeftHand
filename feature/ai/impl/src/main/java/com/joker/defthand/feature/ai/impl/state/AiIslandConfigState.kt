package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.ai.api.model.AiIslandConfig
import com.joker.defthand.feature.ai.api.repository.AiIslandStoreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 灵动岛配置状态持有者。
 *
 * 进程级单例，供悬浮窗服务与设置页共同读写；
 * 持久化统一经 [AiIslandStoreRepository]，仓库由应用入口在启动时绑定。
 *
 * @author Joker.X
 */
object AiIslandConfigState {

    /** 灵动岛外观仓库，由应用入口在启动时绑定。 */
    private lateinit var aiIslandStoreRepository: AiIslandStoreRepository

    private val _config = MutableStateFlow(AiIslandConfig())

    /** 对外暴露的只读配置。 */
    val config: StateFlow<AiIslandConfig> = _config.asStateFlow()

    /**
     * 绑定灵动岛外观仓库。
     *
     * @param repository 灵动岛外观仓库
     * @author Joker.X
     */
    fun bind(repository: AiIslandStoreRepository) {
        aiIslandStoreRepository = repository
    }

    /**
     * 从仓库水合外观配置。
     *
     * 读取是挂起的，水合完成前配置为默认值；悬浮窗与设置页都以状态流驱动，水合后自行收敛。
     *
     * @author Joker.X
     */
    fun initialize() {
        appScope.launch {
            _config.value = aiIslandStoreRepository.getConfig().normalized()
        }
    }

    /**
     * 以变换函数更新配置并持久化。
     *
     * @param transform 配置变换
     * @author Joker.X
     */
    fun update(transform: (AiIslandConfig) -> AiIslandConfig) {
        _config.update { transform(it).normalized() }
        val latest = _config.value
        appScope.launch { aiIslandStoreRepository.saveConfig(latest) }
    }

    /** 恢复默认配置。 */
    fun reset() {
        update { AiIslandConfig() }
    }
}
