package com.joker.defthand.feature.ai.impl.runtime.skill

import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.feature.ai.api.datastore.AiSkillSettings
import com.joker.defthand.feature.ai.api.repository.AiSkillSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 技能启用状态持有者。
 *
 * 启用开关属于技能运行时配置：注册表在读取技能时叠加该状态，管理页读写同一份内存状态，
 * 因此单独放在技能引擎内，而不是页面状态层。内存状态以 [AiSkillSettings] 为准，
 * 持久化统一经 [AiSkillSettingsRepository]，写入先更新内存再异步落盘，失败时保留内存状态。
 *
 * 首次水合在应用级作用域异步完成；管理页通过 [load] 显式等待结果，运行期读取 [isEnabled]
 * 在水合完成前按「未保存即启用」处理，与默认设置一致。
 *
 * @param skillSettingsRepository 技能设置仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
internal class SkillSettingsState @Inject constructor(
    private val skillSettingsRepository: AiSkillSettingsRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 技能设置可变状态源。 */
    private val _settings = MutableStateFlow(AiSkillSettings())

    /** 对外暴露的只读技能设置。 */
    val settings: StateFlow<AiSkillSettings> = _settings.asStateFlow()

    /** 首次水合完成信号。 */
    private val loadedSignal = CompletableDeferred<Unit>()

    /** 读取互斥锁，避免并发水合重复读取。 */
    private val loadMutex = Mutex()

    /** 持久化互斥锁，串行化写回。 */
    private val persistenceMutex = Mutex()

    /** 是否已完成首次读取。 */
    @Volatile
    private var loaded: Boolean = false

    init {
        applicationScope.launch { load() }
    }

    /**
     * 从仓库读取技能设置。
     *
     * 读取成功后切换内存状态并标记已加载；失败时保留默认设置，调用方可重试。
     *
     * @return 读取结果
     * @author Joker.X
     */
    suspend fun load(): Result<Unit> = loadMutex.withLock {
        if (loaded) return@withLock Result.success(Unit)
        val result = runCatching { skillSettingsRepository.getSettings() }
        result.onSuccess { settings ->
            _settings.value = settings.normalized()
            loaded = true
            loadedSignal.complete(Unit)
        }
        result.map { }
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
     * 判断技能是否启用。
     *
     * @param skillId 技能标识
     * @return 未被用户关闭时为 true
     * @author Joker.X
     */
    fun isEnabled(skillId: String): Boolean = skillId !in _settings.value.disabledSkillIds

    /**
     * 当前被关闭的技能标识。
     *
     * @return 被关闭的技能标识集合
     * @author Joker.X
     */
    fun disabledIds(): Set<String> = _settings.value.disabledSkillIds.toSet()

    /**
     * 更新单个技能的启用状态。
     *
     * @param skillId 技能标识
     * @param enabled 是否启用
     * @author Joker.X
     */
    fun setEnabled(skillId: String, enabled: Boolean) {
        val current = _settings.value
        val next = if (enabled) {
            current.copy(disabledSkillIds = current.disabledSkillIds - skillId)
        } else {
            current.copy(disabledSkillIds = current.disabledSkillIds + skillId)
        }
        updateSettings(next)
    }

    /**
     * 清除已卸载技能的开关记录。
     *
     * 卸载后残留的关闭记录会让同名技能重新安装时默认关闭，因此随卸载一并移除。
     *
     * @param skillId 技能标识
     * @author Joker.X
     */
    fun forget(skillId: String) {
        val current = _settings.value
        if (skillId !in current.disabledSkillIds) return
        updateSettings(current.copy(disabledSkillIds = current.disabledSkillIds - skillId))
    }

    /**
     * 收敛并写回设置。
     *
     * 设置无变化时不产生写入；写回在应用级作用域串行执行。
     *
     * @param target 目标设置
     * @author Joker.X
     */
    private fun updateSettings(target: AiSkillSettings) {
        val normalized = target.normalized()
        if (normalized == _settings.value) return
        _settings.value = normalized
        applicationScope.launch {
            persistenceMutex.withLock {
                skillSettingsRepository.saveSettings(_settings.value)
            }
        }
    }
}
