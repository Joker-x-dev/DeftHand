package com.joker.defthand.feature.ai.api.model

/**
 * 可用的端侧模型描述。
 *
 * 模型文件按需下载到应用私有目录，通过 LiteRT-LM 运行；参数与能力来自后端 `ai_model` 表。
 *
 * @param id 唯一标识（后端 name），同时用作本地目录名
 * @param displayName 展示名称
 * @param modelId HuggingFace 仓库标识
 * @param fileName 仓库内模型文件名
 * @param commitHash 固定版本提交哈希
 * @param sizeBytes 模型文件大小（字节）
 * @param minRamGb 建议的最低设备内存（GB）
 * @param supportVision 是否支持图片输入
 * @param supportAudio 是否支持音频输入
 * @param description 模型说明
 * @param downloadUrl 下载地址，非空时优先于仓库字段拼接
 * @param maxContextLength 模型最大上下文长度，0 表示未知
 * @param defaultMaxTokens 默认记忆长度（引擎 maxNumTokens），0 表示用默认
 * @param defaultTopK 默认 Top-K，0 表示用默认
 * @param defaultTopP 默认 Top-P，0 表示用默认
 * @param defaultTemperature 默认温度，0 表示用默认
 * @param accelerators 后端候选，如 ["gpu","cpu"]
 * @param visionAccelerator 视觉编码器后端，如 "gpu"
 * @param speculativeDecoding 是否支持投机解码（Gemma 4 的 MTP）
 * @param supportThinking 是否支持思考过程（capabilities 含 llm_thinking）
 * @param supportAgent 是否支持 Agent 工具调用（taskTypes 含 llm_agent_chat）
 * @param imported 是否为从本地文件导入的模型
 * @author Joker.X
 */
data class LocalModel(
    val id: String,
    val displayName: String,
    val modelId: String,
    val fileName: String,
    val commitHash: String,
    val sizeBytes: Long,
    val minRamGb: Int,
    val supportVision: Boolean,
    val supportAudio: Boolean = false,
    val description: String,
    val downloadUrl: String? = null,
    val maxContextLength: Int = 0,
    val defaultMaxTokens: Int = 0,
    val defaultTopK: Int = 0,
    val defaultTopP: Float = 0f,
    val defaultTemperature: Float = 0f,
    val accelerators: List<String> = emptyList(),
    val visionAccelerator: String? = null,
    val speculativeDecoding: Boolean = false,
    val supportThinking: Boolean = false,
    val supportAgent: Boolean = false,
    val imported: Boolean = false,
)
