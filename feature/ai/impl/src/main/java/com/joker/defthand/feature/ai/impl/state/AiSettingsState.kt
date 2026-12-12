package com.joker.defthand.feature.ai.impl.state

import com.joker.defthand.feature.ai.api.repository.AiPipStoreRepository
import com.joker.defthand.feature.ai.api.repository.AiSettingsStoreRepository
import com.joker.defthand.feature.ai.api.repository.AiTaskVerifyStoreRepository
import com.joker.defthand.core.state.di.ApplicationScope
import com.joker.defthand.core.foundation.util.storage.MMKVUtils
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.joker.defthand.feature.ai.api.model.AiSettingsUiState
import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.repository.CloudModelStoreRepository

/**
 * AI 模式设置状态持有者。
 *
 * 只负责运行参数（选中项、识别模式、确认策略等）的内存状态与持久化：数据库单行表保存运行参数，
 * 任务完成校验开关这类单个布尔偏好单独存于 MMKV；云端模型改由独立表存储（见 `CloudModelStoreRepository`）。
 *
 * @param aiSettingsStoreRepository AI 设置存储仓库
 * @param aiTaskVerifyStoreRepository 任务完成校验开关仓库
 * @param aiPipStoreRepository 小窗开关仓库
 * @param applicationScope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class AiSettingsState @Inject constructor(
    private val aiSettingsStoreRepository: AiSettingsStoreRepository,
    private val aiTaskVerifyStoreRepository: AiTaskVerifyStoreRepository,
    private val aiPipStoreRepository: AiPipStoreRepository,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) {

    /** 内存中的 AI 设置。 */
    private val _uiState = MutableStateFlow(AiSettingsUiState())

    /** 持久化互斥锁，避免并发写覆盖。 */
    private val persistenceMutex = Mutex()

    /** 对外暴露的只读设置状态。 */
    val uiState: StateFlow<AiSettingsUiState> = _uiState.asStateFlow()

    /**
     * 从本地存储恢复 AI 设置。
     *
     * 运行参数取自数据库单行表，完成校验开关单独从 MMKV 水合；两者缺省时保留内存默认值。
     *
     * @author Joker.X
     */
    fun initialize() {
        applicationScope.launch {
            // 清理旧版 MMKV 中遗留的 AI 设置键，运行参数已迁移到数据库存储。
            runCatching { MMKVUtils.remove(LEGACY_MMKV_KEY) }
            val verifyEnabled = runCatching { aiTaskVerifyStoreRepository.getEnabled() }.getOrDefault(false)
            val pipEnabled = runCatching { aiPipStoreRepository.getEnabled() }.getOrDefault(false)
            val pipOperable = runCatching { aiPipStoreRepository.getOperable() }.getOrDefault(false)
            val saved = aiSettingsStoreRepository.getSettings()
            _uiState.value = (saved ?: _uiState.value).copy(
                taskVerifyEnabled = verifyEnabled,
                // 小窗关闭时子开关没有作用对象，水合时按关闭处理，避免停留在无效状态。
                pipEnabled = pipEnabled,
                pipOperable = pipEnabled && pipOperable,
            )
        }
    }

    /**
     * 选中云端模型并切换为云端推理。
     *
     * @param id 云端模型标识
     * @author Joker.X
     */
    fun selectCloudModel(id: String) = update { it.copy(selectedCloudModelId = id, useLocalModel = false) }

    /**
     * 清除选中的云端模型（模型被删除时调用，避免悬空引用）。
     *
     * @author Joker.X
     */
    fun clearSelectedCloudModel() = update { it.copy(selectedCloudModelId = "") }

    /**
     * 更新识别模式。
     *
     * @param value 识别模式
     * @author Joker.X
     */
    fun updateRecognitionMode(value: RecognitionMode) = update { it.copy(recognitionMode = value) }

    /**
     * 更新选中的端侧模型。
     *
     * @param id 模型标识，空字符串表示清除选择
     * @author Joker.X
     */
    fun updateSelectedLocalModel(id: String) = update { it.copy(selectedLocalModelId = id) }

    /**
     * 更新是否使用端侧模型推理。
     *
     * @param value 是否使用端侧模型
     * @author Joker.X
     */
    fun updateUseLocalModel(value: Boolean) = update { it.copy(useLocalModel = value) }

    /**
     * 更新执行确认策略。
     *
     * @param value 策略索引，取值 0..2
     * @author Joker.X
     */
    fun updateConfirmPolicy(value: Int) = update { it.copy(confirmPolicy = value.coerceIn(0, 2)) }

    /**
     * 更新单次感知最大元素数量。
     *
     * @param value 元素数量
     * @author Joker.X
     */
    fun updateElementLimit(value: Int) = update {
        it.copy(elementLimit = value.coerceIn(AiSettingsUiState.ELEMENT_LIMIT_RANGE))
    }

    /**
     * 更新任务结束后的完成校验开关。
     *
     * 关闭时模型输出 done 即视为任务完成，不再追加一次验收推理；该开关不在数据库单行表内，
     * 因此单独写 MMKV，不触发运行参数落库。
     *
     * @param value 是否启用完成校验
     * @author Joker.X
     */
    fun updateTaskVerifyEnabled(value: Boolean) {
        _uiState.update { it.copy(taskVerifyEnabled = value) }
        applicationScope.launch {
            aiTaskVerifyStoreRepository.saveEnabled(value)
        }
    }

    /**
     * 更新小窗打开开关。
     *
     * 关闭时同步清掉「允许在小窗内操作」：小窗不再出现，该开关保留开启状态没有意义。
     *
     * @param value 是否启用小窗
     * @author Joker.X
     */
    fun updatePipEnabled(value: Boolean) {
        _uiState.update {
            it.copy(pipEnabled = value, pipOperable = if (value) it.pipOperable else false)
        }
        // 两个开关单独存于 MMKV，不触发运行参数落库。
        applicationScope.launch {
            aiPipStoreRepository.saveEnabled(value)
            if (!value) aiPipStoreRepository.saveOperable(false)
        }
    }

    /**
     * 更新「允许在小窗内操作」开关。
     *
     * @param value 是否允许在小窗内操作
     * @author Joker.X
     */
    fun updatePipOperable(value: Boolean) {
        _uiState.update { it.copy(pipOperable = value) }
        applicationScope.launch { aiPipStoreRepository.saveOperable(value) }
    }

    /**
     * 原子更新内存状态并持久化最新快照。
     *
     * @param transform 状态转换函数
     * @author Joker.X
     */
    private fun update(transform: (AiSettingsUiState) -> AiSettingsUiState) {
        _uiState.update(transform)
        applicationScope.launch {
            persistenceMutex.withLock {
                aiSettingsStoreRepository.saveSettings(_uiState.value)
            }
        }
    }

    private companion object {
        /** 旧版 MMKV 中保存 AI 设置的键，仅用于启动时清理。 */
        const val LEGACY_MMKV_KEY = "ai_settings"
    }
}