package com.joker.defthand.feature.ai.impl.runtime.local

import com.google.ai.edge.litertlm.BackendType
import com.google.ai.edge.litertlm.ModelInfo
import com.google.ai.edge.litertlm.ModelType
import com.google.ai.edge.litertlm.Modality

/**
 * 端侧模型运行时信息。
 *
 * 从模型文件元数据读取的、用于配置引擎的能力与限制。
 *
 * @param maxContextTokens 模型支持的最大上下文 token 数
 * @param supportsVision 是否支持图片输入
 * @param supportsAudio 是否支持音频输入
 * @param supportsSpeculativeDecoding 是否支持投机解码（Gemma 4 的 MTP）
 * @param visionBackends 视觉编码器可用的后端
 * @author Joker.X
 */
data class LocalModelRuntimeInfo(
    val maxContextTokens: Int,
    val supportsVision: Boolean,
    val supportsAudio: Boolean,
    val supportsSpeculativeDecoding: Boolean,
    val visionBackends: List<BackendType>,
)

/**
 * 端侧模型元数据读取器。
 *
 * 参考 Google AI Edge Gallery：直接读模型文件的元数据来配置引擎，而不是硬编码，
 * 从而正确决定上下文长度、是否支持图片/音频、视觉编码器可用后端与是否可投机解码。
 *
 * @author Joker.X
 */
object LocalModelInspector {

    /** 读取结果缓存，按模型文件路径索引。 */
    private val cache = HashMap<String, LocalModelRuntimeInfo?>()

    /**
     * 读取模型文件的运行时信息。
     *
     * @param path 模型文件路径
     * @return 运行时信息，读取失败时为 null
     * @author Joker.X
     */
    @Synchronized
    fun inspect(path: String): LocalModelRuntimeInfo? {
        if (cache.containsKey(path)) return cache[path]
        val info = runCatching {
            ModelInfo.from(path).use { modelInfo ->
                if (modelInfo.modelType != ModelType.LLM) return@use null
                val modalities = modelInfo.inputModalities()
                val speculative = (modelInfo as? ModelInfo.Llm)?.hasSpeculativeDecodingSupport() == true
                LocalModelRuntimeInfo(
                    maxContextTokens = modelInfo.maxContextTokens(),
                    supportsVision = modalities.vision,
                    supportsAudio = modalities.audio,
                    supportsSpeculativeDecoding = speculative,
                    visionBackends = modelInfo.supportedBackends(Modality.VISION),
                )
            }
        }.getOrNull()
        cache[path] = info
        return info
    }
}