package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings
import com.joker.defthand.feature.ai.api.datastore.toCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.repository.AiToolCatalogSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.AgentToolDispatcher
import com.joker.defthand.feature.ai.impl.state.AiImageGenSettingsState
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.joker.defthand.feature.ai.impl.coordinator.AiAgentChatController
import com.joker.defthand.feature.ai.impl.model.AiToolGroup

/**
 * 工具目录开关状态持有者。
 *
 * 进程级单例，供工具列表页读写开关并对外提供运行期工具目录开关：内存状态以
 * [AiToolCatalogSettings] 为准，持久化统一经 [AiToolCatalogSettingsRepository]，
 * [catalogOptions] 是由持久化设置转换出的 [AgentToolCatalogOptions]。
 *
 * 运行期接入点：`AiAgentChatController.start` 构造 [AgentToolCatalogOptions] 的位置应读取
 * [catalogOptions]，使工具列表页的开关进入下一轮运行；Agent 循环与 Provider 不感知持久化设置。
 *
 * 默认值来自 [AiToolCatalogSettings] 的字段默认值，与 [AgentToolCatalogOptions] 默认值一致，
 * 因此未保存过设置时运行期目录不受影响。
 *
 * @param aiToolCatalogSettingsRepository 工具目录设置仓库
 * @param requirementRegistry 工具需求注册表
 * @param toolDispatcher 工具执行聚合器，提供已接入执行层的工具名集合
 * @param applicationScope 应用级协程作用域
 * @param imageGenSettingsState 生图设置状态，决定生图工具是否发布
 * @author Joker.X
 */
@Singleton
internal class AiToolCatalogState @Inject constructor(
    private val aiToolCatalogSettingsRepository: AiToolCatalogSettingsRepository,
    requirementRegistry: AgentToolRequirementRegistry,
    toolDispatcher: AgentToolDispatcher,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
    imageGenSettingsState: AiImageGenSettingsState,
) {

    /** 工具目录布局，按分区推导分组与单项开关的前置条件。 */
    private val layout = AiToolCatalogLayout(
        registry = requirementRegistry,
        implementedTools = toolDispatcher.supportedToolNames,
    )

    /** 持久化互斥锁，串行化设置写回。 */
    private val persistenceMutex = Mutex()

    /** 读取互斥锁，避免并发水合重复读取。 */
    private val loadMutex = Mutex()

    /** 内存中的工具目录设置。 */
    private val _settings = MutableStateFlow(AiToolCatalogSettings())

    /** 对外暴露的只读工具目录设置。 */
    val settings: StateFlow<AiToolCatalogSettings> = _settings.asStateFlow()

    /** 对外暴露的运行期工具目录开关。 */
    val catalogOptions: StateFlow<AgentToolCatalogOptions> = combine(
        _settings,
        imageGenSettingsState.settings,
    ) { settings, imageGen ->
        // 生图工具仅由 AI 生图开关控制，关闭时不进入模型工具目录。
        settings.toCatalogOptions().copy(imageGenTools = imageGen.enabled)
    }.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = _settings.value.toCatalogOptions(),
    )

    /** 对外暴露的工具分组，随设置变化重新计算。 */
    val groups: StateFlow<List<AiToolGroup>> = _settings
        .map { settings -> layout.groups(settings) }
        .stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = layout.groups(_settings.value),
        )

    /** 是否已完成首次读取。 */
    private var loaded: Boolean = false

    /**
     * 从仓库读取工具目录设置。
     *
     * 读取成功后切换内存状态并标记已加载；失败时保留默认设置，调用方可重试。
     *
     * @return 读取结果
     * @author Joker.X
     */
    suspend fun load(): Result<Unit> = loadMutex.withLock {
        if (loaded) return@withLock Result.success(Unit)
        val result = runCatching { aiToolCatalogSettingsRepository.getSettings() }
        result.onSuccess { settings ->
            _settings.value = settings.normalized()
            loaded = true
        }
        result.map { }
    }

    /**
     * 更新单个工具的开关。
     *
     * 开启时同时打开工具依赖的分组开关，关闭时只加入单工具禁用集合，避免整组工具被意外关闭。
     *
     * @param name 工具名
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun setToolEnabled(name: String, enabled: Boolean) {
        val current = _settings.value
        val next = if (enabled) {
            val unlocked = layout.requiredOptions(name).fold(current) { settings, option ->
                option.enabled(settings)
            }
            unlocked.copy(disabledTools = unlocked.disabledTools - name)
        } else {
            current.copy(disabledTools = current.disabledTools + name)
        }
        updateSettings(next)
    }

    /**
     * 切换精简工具模式。
     *
     * @param enabled 是否启用精简模式
     * @author Joker.X
     */
    fun setCompactMode(enabled: Boolean) {
        updateSettings(_settings.value.copy(compactMode = enabled))
    }

    /**
     * 更新整组工具的开关。
     *
     * 开启时打开组内工具依赖的全部分组开关并移出禁用集合；关闭时把组内工具全部加入禁用集合。
     *
     * @param category 分区类别
     * @param enabled 是否整组启用
     * @author Joker.X
     */
    fun setGroupEnabled(category: AgentToolCategory, enabled: Boolean) {
        val names = layout.toolNames(category)
        if (names.isEmpty()) return
        val current = _settings.value
        val next = if (enabled) {
            var unlocked = current
            names.forEach { name ->
                unlocked = layout.requiredOptions(name).fold(unlocked) { settings, option ->
                    option.enabled(settings)
                }
            }
            unlocked.copy(disabledTools = unlocked.disabledTools - names.toSet())
        } else {
            current.copy(disabledTools = current.disabledTools + names)
        }
        updateSettings(next)
    }

    /**
     * 收敛并写回设置。
     *
     * 设置无变化时不产生写入；写回在应用级作用域串行执行，失败时保留内存状态。
     *
     * @param target 目标设置
     * @author Joker.X
     */
    private fun updateSettings(target: AiToolCatalogSettings) {
        val normalized = target.normalized()
        if (normalized == _settings.value) return
        _settings.value = normalized
        applicationScope.launch {
            persistenceMutex.withLock {
                aiToolCatalogSettingsRepository.saveSettings(_settings.value)
            }
        }
    }
}