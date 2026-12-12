package com.joker.defthand.feature.ai.api.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.feature.ai.api.model.AiModelDefaultConfig

/**
 * AI 端侧模型列表预览数据
 *
 * @author Joker.X
 */
val previewAiModels = listOf(
    AiModel(
        id = 1,
        name = "Gemma-4-E2B-it",
        modelId = "litert-community/gemma-4-E2B-it-litert-lm",
        modelFile = "gemma-4-E2B-it.litertlm",
        commitHash = "6e5c4f1e395deb959c494953478fa5cec4b8008f",
        sizeInBytes = "2588147712",
        minDeviceMemoryInGb = 8,
        llmSupportImage = true,
        llmSupportAudio = true,
        capabilities = listOf("speculative_decoding"),
        defaultConfig = AiModelDefaultConfig(
            topK = 64,
            topP = 0.95,
            temperature = 1.0,
            maxContextLength = 32000,
            maxTokens = 4000,
            accelerators = "gpu,cpu",
            visionAccelerator = "gpu",
        ),
        description = "Gemma 4 E2B，支持图文输入，32K 上下文，综合能力好，推荐首选。",
        status = 1,
        sort = 0,
    ),
    AiModel(
        id = 2,
        name = "Qwen2.5-1.5B-Instruct",
        modelId = "litert-community/Qwen2.5-1.5B-Instruct",
        modelFile = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        commitHash = "19edb84c69a0212f29a6ef17ba0d6f278b6a1614",
        sizeInBytes = "1597931520",
        minDeviceMemoryInGb = 6,
        llmSupportImage = false,
        description = "通义千问 1.5B，中文表现较好。",
        status = 1,
        sort = 1,
    ),
    AiModel(
        id = 3,
        name = "Gemma3-1B-IT",
        modelId = "litert-community/Gemma3-1B-IT",
        modelFile = "gemma3-1b-it-int4.litertlm",
        commitHash = "42d538a932e8d5b12e6b3b455f5572560bd60b2c",
        sizeInBytes = "584417280",
        minDeviceMemoryInGb = 6,
        llmSupportImage = false,
        description = "轻量文本模型，体积小、启动快，适合低配设备。",
        status = 1,
        sort = 2,
    ),
)

/**
 * AI 端侧模型列表预览参数提供者
 *
 * @author Joker.X
 */
class AiModelPreviewParameterProvider : PreviewParameterProvider<List<AiModel>> {

    override val values: Sequence<List<AiModel>>
        get() = sequenceOf(
            previewAiModels, // 正常列表
            listOf(previewAiModels.first()), // 单条数据
            emptyList(), // 空列表
        )
}
