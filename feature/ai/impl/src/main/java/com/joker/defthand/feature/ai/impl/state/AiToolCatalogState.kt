package com.joker.defthand.feature.ai.impl.state

import kotlinx.coroutines.CancellationException
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiToolCatalogSettings
import com.joker.defthand.feature.ai.api.datastore.toCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolCatalogOptions
import com.joker.defthand.feature.ai.api.model.agent.AgentToolRequirementRegistry
import com.joker.defthand.feature.ai.api.repository.AiToolCatalogSettingsRepository
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.AgentToolCategory
import com.joker.defthand.feature.ai.impl.model.ModelToolGroup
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
    private val imageGenSettingsState: AiImageGenSettingsState,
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

    /** 最新设置未持久化时保留会话内的禁用选择，并向页面提供重试。 */
    private val _saveFailed = MutableStateFlow(false)

    /** 持久化失败状态。 */
    val saveFailed = _saveFailed.asStateFlow()

    /**
     * 直接从当前设置构造执行策略，避免异步派生流还未同步。
     * @return 本次调用的用户策略
     */
    fun currentOptions(): AgentToolCatalogOptions =
        _settings.value.runtimeOptions().copy(imageGenTools = imageGenSettingsState.settings.value.enabled)

    /**
     * 将领域开关投影到执行动作，兼容旧单项禁用列表。
     * @return 供主对话、子任务和定时任务使用的运行策略
     */
    private fun AiToolCatalogSettings.runtimeOptions(): AgentToolCatalogOptions =
        toCatalogOptions().copy(disabledTools = ModelToolGroup.disabledActions(disabledTools))

    /** 对外暴露的只读工具目录设置。 */
    val settings: StateFlow<AiToolCatalogSettings> = _settings.asStateFlow()

    /** 对外暴露的运行期工具目录开关。 */
    val catalogOptions: StateFlow<AgentToolCatalogOptions> = combine(
        _settings,
        imageGenSettingsState.settings,
    ) { settings, imageGen ->
        // 生图工具仅由 AI 生图开关控制，关闭时不进入模型工具目录。
        settings.runtimeOptions().copy(imageGenTools = imageGen.enabled)
    }.stateIn(
        scope = applicationScope,
        started = SharingStarted.Eagerly,
        initialValue = _settings.value.runtimeOptions(),
    )

    /** 对外暴露的工具分组，随设置变化重新计算。 */
    val groups: StateFlow<List<AiToolGroup>> = _settings
        .map { settings -> layout.groups(settings) }
        .stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = layout.groups(_settings.value),
        )

    /**
     * 同步复核分组与工具开关，避免等待授权期间的设置变更被旧快照覆盖。
     * @param name 工具名称
     * @return 当前设置是否允许调用
     */
    fun isEnabled(name: String): Boolean {
        val current = _settings.value
        if (name == "generate_image" && !imageGenSettingsState.settings.value.enabled) return false
        return name !in ModelToolGroup.disabledActions(current.disabledTools) && layout.requiredOptions(name).all { it.isEnabled(current) }
    }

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
        val result = try {
            Result.success(aiToolCatalogSettingsRepository.getSettings())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Result.failure(error)
        }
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
        setToolsEnabled(setOf(name), enabled)
    }

    /**
     * 原子修改指定工具，分组依赖解锁时保留同组其他工具的禁用意图。
     * @param names 通过本次授权校验的工具
     * @param enabled 目标状态
     */
    fun setToolsEnabled(names: Set<String>, enabled: Boolean) {
        if (names.isEmpty()) return
        val current = _settings.value
        if (!enabled) {
            updateSettings(current.copy(disabledTools = ModelToolGroup.switchIds(current.disabledTools + names)))
            return
        }
        updateSettings(enabledSettings(current, names))
    }

    /**
     * 根据原始偏好计算单项开启结果，保留同组其他工具的禁用状态。
     * @param current 原始偏好
     * @param names 明确选择的名称
     * @return 目标设置
     */
    private fun enabledSettings(current: AiToolCatalogSettings, names: Set<String>): AiToolCatalogSettings {
        val previous = layout.groups(current).flatMap { it.tools }.filter { it.enabled }.map { it.name }.toSet()
        val unlocked = names.flatMap { layout.requiredOptions(it) }.distinct()
            .fold(current) { settings, option -> option.enabled(settings) }
        // 解锁共享分组可能顺带启用其他工具，只有目标项允许改变状态。
        val unintended = layout.groups(unlocked).flatMap { it.tools }
            .filter { it.enabled && it.name !in previous && it.name !in names }.map { it.name }
        val remaining = (ModelToolGroup.disabledActions(unlocked.disabledTools) + unintended) - names
        return unlocked.copy(disabledTools = ModelToolGroup.switchIds(remaining)).normalized()
    }

    /**
     * 确认后的聊天开关先持久化再发布，期间用户的新选择优先。
     * @param name 目标工具名
     * @param expected 展示确认卡时的设置
     * @param valid 原请求是否仍有效
     * @return 持久化成功且仍可启用时为真
     */
    suspend fun enableFromChat(name: String, expected: AiToolCatalogSettings, valid: () -> Boolean): Boolean =
        persistenceMutex.withLock {
            if (!valid() || _settings.value != expected) return@withLock false
            val target = enabledSettings(expected, setOf(name))
            if (aiToolCatalogSettingsRepository.saveSettings(target).isFailure) return@withLock false
            if (!valid() || !_settings.compareAndSet(expected, target)) {
                // 会话失效或用户并发修改时恢复最新偏好。
                _saveFailed.value = aiToolCatalogSettingsRepository.saveSettings(_settings.value).isFailure
                return@withLock false
            }
            _saveFailed.value = false
            isEnabled(name)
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
        setToolsEnabled(layout.toolNames(category).toSet(), enabled)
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
        persistCurrent()
    }

    /**
     * 持久化独立设置页的开关，写入失败时保留原值。
     * @param name 动作名称
     * @param enabled 用户选择
     * @return 写入成功且未被并发操作替换
     */
    suspend fun saveToolEnabled(name: String, enabled: Boolean): Boolean = persistenceMutex.withLock {
        val before = _settings.value
        val target = if (enabled) enabledSettings(before, setOf(name)) else before.copy(
            disabledTools = ModelToolGroup.switchIds(before.disabledTools + name),
        ).normalized()
        if (aiToolCatalogSettingsRepository.saveSettings(target).isFailure) return@withLock false
        if (!_settings.compareAndSet(before, target)) {
            // 用户在写入期间更改目录，以最新选择为准。
            _saveFailed.value = aiToolCatalogSettingsRepository.saveSettings(_settings.value).isFailure
            return@withLock false
        }
        _saveFailed.value = false
        isEnabled(name) == enabled
    }

    /** 重试时只写最新设置，旧状态不得覆盖其后的关闭操作。 */
    fun retrySave() {
        if (_saveFailed.value) persistCurrent()
    }

    /** 串行保存最新设置，忽略已过期的失败结果。 */
    private fun persistCurrent() {
        applicationScope.launch {
            persistenceMutex.withLock {
                val current = _settings.value
                val result = aiToolCatalogSettingsRepository.saveSettings(current)
                if (_settings.value == current) _saveFailed.value = result.isFailure
            }
        }
    }
}