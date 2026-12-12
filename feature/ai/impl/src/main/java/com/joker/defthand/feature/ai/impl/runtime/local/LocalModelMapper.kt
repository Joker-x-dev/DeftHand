package com.joker.defthand.feature.ai.impl.runtime.local

import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.feature.ai.api.model.LocalModel

/**
 * 后端模型转换为端侧运行时模型描述。
 *
 * 供网络仓库、本地仓库与页面共用，避免重复映射。
 *
 * @return 端侧模型描述
 * @author Joker.X
 */
fun AiModel.toLocalModel(): LocalModel = LocalModel(
    id = name,
    displayName = name,
    modelId = modelId,
    fileName = modelFile,
    commitHash = commitHash,
    sizeBytes = sizeInBytes.toLongOrNull() ?: 0L,
    minRamGb = minDeviceMemoryInGb ?: 0,
    supportVision = llmSupportImage,
    supportAudio = llmSupportAudio,
    description = description.orEmpty(),
    downloadUrl = url,
    maxContextLength = defaultConfig?.maxContextLength ?: 0,
    defaultMaxTokens = defaultConfig?.maxTokens ?: 0,
    defaultTopK = defaultConfig?.topK ?: 0,
    defaultTopP = defaultConfig?.topP?.toFloat() ?: 0f,
    defaultTemperature = defaultConfig?.temperature?.toFloat() ?: 0f,
    accelerators = defaultConfig?.accelerators
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        .orEmpty(),
    visionAccelerator = defaultConfig?.visionAccelerator,
    speculativeDecoding = capabilities.contains("speculative_decoding"),
    supportThinking = capabilities.contains("llm_thinking"),
    supportAgent = taskTypes.contains("llm_agent_chat"),
)
