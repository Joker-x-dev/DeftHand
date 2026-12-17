package com.joker.defthand.feature.ai.api.model.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend

/**
 * 生图模型预设。
 *
 * @param id 模型标识
 * @param label 预设展示名
 * @param note 预设能力说明
 * @author Joker.X
 */
data class ImageGenModelPreset(
    val id: String,
    val label: String,
    val note: String,
)

/**
 * 各生图渠道的常用模型预设目录。
 *
 * @author Joker.X
 */
object ImageGenModelPresets {

    /** Gemini 预设。 */
    val GEMINI: List<ImageGenModelPreset> = listOf(
        ImageGenModelPreset("gemini-nano-banana-2.1", "Nano Banana 2.1", "主力推荐 · 1K/2K/4K 与多图一致"),
        ImageGenModelPreset("gemini-3.1-flash-lite-image", "Nano Banana 2 Lite", "极速低价 · 仅 1K 分辨率"),
        ImageGenModelPreset("gemini-3.1-flash-image", "Nano Banana 2", "支持 1K~4K 与多参考图"),
        ImageGenModelPreset("gemini-3-pro-image", "Nano Banana Pro", "专业排版与复杂指令推理"),
        ImageGenModelPreset("gemini-2.5-flash-image", "Nano Banana 1", "固定分辨率经典模型"),
    )

    /** OpenAI 兼容渠道预设。 */
    val OPENAI_COMPATIBLE: List<ImageGenModelPreset> = listOf(
        ImageGenModelPreset("gpt-image-2.6-flare", "GPT-Image 2.6 Flare", "OpenAI 快速高质量出图"),
        ImageGenModelPreset("gpt-image-2.6-sunburst", "GPT-Image 2.6 Sunburst", "OpenAI 精细编辑与高保真"),
        ImageGenModelPreset("gpt-image-2.5-flare", "GPT-Image 2.5 Flare", "OpenAI 2.5 快速主力"),
        ImageGenModelPreset("gpt-image-2.5-sunburst", "GPT-Image 2.5 Sunburst", "OpenAI 2.5 精细编辑"),
        ImageGenModelPreset("gpt-image-1.5", "GPT-Image 1.5", "广泛兼容版本"),
    )

    /** xAI 预设。 */
    val XAI: List<ImageGenModelPreset> = listOf(
        ImageGenModelPreset("grok-imagine-image-2.0", "Grok Imagine 2.0", "xAI 生图与最多 5 张参考图编辑"),
    )

    /** 豆包 Seedream 预设。 */
    val DOUBAO: List<ImageGenModelPreset> = listOf(
        ImageGenModelPreset("doubao-seedream-5-5-261028", "Seedream 5.5", "最新主力 · 1K/2K 写实与原生透明底"),
        ImageGenModelPreset("doubao-seedream-5-0-pro-260628", "Seedream 5.0 Pro", "1K/2K 精准编辑与高细节"),
        ImageGenModelPreset("doubao-seedream-5-0-flash-260915", "Seedream 5.0 Flash", "1K/2K 响应迅速"),
        ImageGenModelPreset("doubao-seedream-5-0-lite-260128", "Seedream 5.0 Lite", "支持 2K/4K 与高分辨率出图"),
        ImageGenModelPreset("doubao-seedream-4-5-251128", "Seedream 4.5", "经典 2K/4K 高质"),
    )

    /** 千问预设。 */
    val QWEN: List<ImageGenModelPreset> = listOf(
        ImageGenModelPreset("qwen-image-2.0-pro", "Qwen-Image 2.0 Pro", "主力推荐 · 中文排版与写实极强"),
        ImageGenModelPreset("qwen-image-2.0", "Qwen-Image 2.0", "加速版 · 速度与效果均衡"),
    )

    /** 硅基流动预设。 */
    val SILICONFLOW: List<ImageGenModelPreset> = listOf(
        ImageGenModelPreset("Qwen/Qwen-Image", "Qwen-Image", "硅基流动 · 综合与中文表现优秀"),
        ImageGenModelPreset("Qwen/Qwen-Image-Edit-2509", "Qwen-Image-Edit", "硅基流动 · 支持图生图编辑"),
        ImageGenModelPreset("Kwai-Kolors/Kolors", "可图 Kolors", "硅基流动 · 高性价比文生图"),
        ImageGenModelPreset("black-forest-labs/FLUX.1-schnell", "FLUX.1 Schnell", "硅基流动 · 极速文生图"),
    )

    /**
     * 查询指定渠道的预设列表。
     *
     * @param backend 生图渠道
     * @return 预设列表
     * @author Joker.X
     */
    fun forBackend(backend: ImageGenBackend): List<ImageGenModelPreset> = when (backend) {
        ImageGenBackend.GEMINI -> GEMINI
        ImageGenBackend.OPENAI_COMPATIBLE -> OPENAI_COMPATIBLE
        ImageGenBackend.XAI -> XAI
        ImageGenBackend.DOUBAO -> DOUBAO
        ImageGenBackend.QWEN -> QWEN
        ImageGenBackend.SILICONFLOW -> SILICONFLOW
    }
}
