package com.joker.defthand.feature.ai.api.repository

import com.joker.defthand.feature.ai.api.model.RecognitionMode
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.model.LocalModelConfig
import com.joker.defthand.feature.ai.api.model.ModelBackend
import com.joker.defthand.feature.ai.api.database.AiLocalModelConfigDataSource
import com.joker.defthand.core.state.di.ApplicationScope
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 端侧模型个性化设置仓库（库驱动）。
 *
 * 唯一存储来源是本地数据库表；内存里的 [configs] 由表的 `Flow` 实时同步，
 * 供引擎等需要同步读取当前参数的场景使用。未设置过的模型返回默认参数。
 *
 * @param aiLocalModelConfigDataSource 个性化设置本地数据源
 * @param scope 应用级协程作用域
 * @author Joker.X
 */
@Singleton
class LocalModelConfigStoreRepository @Inject constructor(
    private val aiLocalModelConfigDataSource: AiLocalModelConfigDataSource,
    @param:ApplicationScope scope: CoroutineScope,
) {

    /** 各模型个性化设置，内存缓存由数据库 Flow 同步。 */
    private val _configs = MutableStateFlow<Map<String, LocalModelConfig>>(emptyMap())

    /** 对外暴露的只读个性化设置。 */
    val configs: StateFlow<Map<String, LocalModelConfig>> = _configs.asStateFlow()

    init {
        scope.launch {
            aiLocalModelConfigDataSource.observeAll().collect { _configs.value = it }
        }
    }

    /**
     * 读取指定模型的个性化设置，未设置时返回默认值。
     *
     * @param modelId 模型标识
     * @return 推理参数
     * @author Joker.X
     */
    fun config(modelId: String): LocalModelConfig = _configs.value[modelId] ?: LocalModelConfig()

    /**
     * 读取指定模型的个性化覆盖值，未设置时为 null。
     *
     * @param modelId 模型标识
     * @return 用户覆盖值，未设置时为 null
     * @author Joker.X
     */
    fun override(modelId: String): LocalModelConfig? = _configs.value[modelId]

    /**
     * 计算模型的实际推理参数：优先用户覆盖值，否则用后端下发的默认值（模型元数据），
     * 后端未提供时回落到 App 默认值；思考开关始终使用全局值。
     *
     * @param model 端侧模型
     * @param defaultThinkingEnabled AI 设置页的端侧思考开关
     * @return 实际推理参数
     * @author Joker.X
     */
    fun effective(model: LocalModel, defaultThinkingEnabled: Boolean = false): LocalModelConfig {
        override(model.id)?.let { saved ->
            // 已保存的窗口小于工具声明下限时按模型能力抬高，避免每次请求都在预填充阶段失败。
            val normalized = if (model.supportAgent) {
                val floor = agentContextFloor(model)
                if (saved.maxNumTokens >= floor) saved else saved.copy(maxNumTokens = floor)
            } else {
                saved
            }
            // 端侧思考开关统一由 AI 设置控制，忽略历史保存的按模型值。
            return normalized.copy(thinkingEnabled = defaultThinkingEnabled)
        }
        // 后端取兼容加速器的首项（与 Gallery 的 accelerators[0] 默认一致）。
        val backend = when (model.accelerators.firstOrNull()?.lowercase()) {
            "cpu" -> ModelBackend.CPU
            "gpu" -> ModelBackend.GPU
            else -> ModelBackend.GPU
        }
        return LocalModelConfig(
            backend = backend,
            maxNumTokens = defaultMemoryTokens(model),
            topK = model.defaultTopK.takeIf { it > 0 } ?: LocalModelConfig.DEFAULT_TOP_K,
            topP = model.defaultTopP.takeIf { it > 0f } ?: LocalModelConfig.DEFAULT_TOP_P,
            temperature = model.defaultTemperature.takeIf { it > 0f } ?: LocalModelConfig.DEFAULT_TEMPERATURE,
            // 视觉模型默认综合，非视觉模型只能节点。
            recognitionMode = if (model.supportVision) RecognitionMode.AUTO else RecognitionMode.NODE,
            // 未单独设置时跟随全局「默认开启深度思考」，与云端新建配置的默认值保持一致。
            thinkingEnabled = defaultThinkingEnabled,
        )
    }

    /**
     * 计算模型的默认记忆长度（引擎上下文）。
     *
     * 与 Google AI Edge Gallery 一致：默认取导入时填写的 [LocalModel.defaultMaxTokens]（后端
     * `defaultConfig.maxTokens`），上限为模型真实上下文 [LocalModel.maxContextLength]。
     * 后端未声明默认值（如手动导入的模型）时退回模型上下文，再退回 App 默认值；
     * 用户可在「性能调节」里按设备实际情况调高到模型上限。
     *
     * @param model 端侧模型
     * @return 默认记忆长度（token）
     * @author Joker.X
     */
    private fun defaultMemoryTokens(model: LocalModel): Int {
        val base = when {
            model.defaultMaxTokens > 0 -> model.defaultMaxTokens
            model.maxContextLength > 0 -> model.maxContextLength
            else -> LocalModelConfig.DEFAULT_MAX_TOKENS
        }
        // Agent 模型必须容纳全量工具声明，低于下限时用下限作为默认值。
        val preferred = if (model.supportAgent) {
            maxOf(base, LocalModelConfig.AGENT_MIN_CONTEXT_TOKENS)
        } else {
            base
        }
        return if (model.maxContextLength > 0) {
            preferred.coerceIn(1, model.maxContextLength)
        } else {
            preferred
        }
    }

    /**
     * Agent 模型可用的上下文下限，受模型声明的上下文长度约束。
     *
     * @param model 端侧模型
     * @return 下限 token 数
     * @author Joker.X
     */
    private fun agentContextFloor(model: LocalModel): Int {
        val floor = LocalModelConfig.AGENT_MIN_CONTEXT_TOKENS
        return if (model.maxContextLength > 0) {
            minOf(floor, model.maxContextLength).coerceAtLeast(1)
        } else {
            floor
        }
    }

    /**
     * 保存指定模型的个性化设置。
     *
     * @param modelId 模型标识
     * @param config 推理参数
     * @author Joker.X
     */
    suspend fun save(modelId: String, config: LocalModelConfig) {
        aiLocalModelConfigDataSource.upsert(modelId, config)
    }

    /**
     * 清除指定模型的个性化设置（恢复后端默认）。
     *
     * @param modelId 模型标识
     * @author Joker.X
     */
    suspend fun reset(modelId: String) {
        aiLocalModelConfigDataSource.delete(modelId)
    }
}
