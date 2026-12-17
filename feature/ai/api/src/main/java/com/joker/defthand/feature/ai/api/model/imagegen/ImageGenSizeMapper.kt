package com.joker.defthand.feature.ai.api.model.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 各生图渠道的尺寸与比例映射规则。
 *
 * 不同渠道对比例、画质、分辨率的参数表达不同，映射集中在此以保证试画、工具与界面口径一致。
 *
 * @author Joker.X
 */
object ImageGenSizeMapper {

    /**
     * OpenAI 图片接口的 size 参数。
     *
     * @param aspectRatio 画面宽高比
     * @param model 模型标识
     * @return size 参数值
     * @author Joker.X
     */
    fun openAiSize(aspectRatio: ImageGenAspectRatio, model: String): String {
        val lower = model.trim().lowercase()
        val isGptImage = lower.startsWith("gpt-image")
        if (aspectRatio == ImageGenAspectRatio.AUTO) {
            return if (isGptImage) "auto" else "1024x1024"
        }
        return if (isGptImage) {
            when (aspectRatio) {
                ImageGenAspectRatio.RATIO_1_1 -> "1024x1024"
                ImageGenAspectRatio.RATIO_16_9,
                ImageGenAspectRatio.RATIO_4_3,
                ImageGenAspectRatio.RATIO_3_2,
                -> "1536x1024"

                ImageGenAspectRatio.RATIO_9_16,
                ImageGenAspectRatio.RATIO_3_4,
                ImageGenAspectRatio.RATIO_2_3,
                -> "1024x1536"

                ImageGenAspectRatio.AUTO -> "auto"
            }
        } else {
            when (aspectRatio) {
                ImageGenAspectRatio.RATIO_1_1 -> "1024x1024"
                ImageGenAspectRatio.RATIO_16_9 -> "1792x1024"
                ImageGenAspectRatio.RATIO_9_16 -> "1024x1792"
                ImageGenAspectRatio.RATIO_4_3 -> "1280x960"
                ImageGenAspectRatio.RATIO_3_4 -> "960x1280"
                ImageGenAspectRatio.RATIO_3_2 -> "1536x1024"
                ImageGenAspectRatio.RATIO_2_3 -> "1024x1536"
                ImageGenAspectRatio.AUTO -> "1024x1024"
            }
        }
    }

    /**
     * OpenAI 图片接口的 quality 参数。
     *
     * @param configuredQuality 配置的显式画质
     * @param resolution 请求的清晰度档位
     * @return quality 参数值，标准画质时不发送参数并返回 null
     * @author Joker.X
     */
    fun openAiQuality(configuredQuality: String, resolution: ImageGenResolution): String? {
        val trimmed = configuredQuality.trim().lowercase()
        if (trimmed in setOf("low", "medium", "high")) return trimmed
        return when (resolution) {
            ImageGenResolution.R_1K -> null
            ImageGenResolution.R_2K, ImageGenResolution.R_4K -> "high"
        }
    }

    /**
     * xAI 图片接口的 resolution 参数。
     *
     * @param resolution 清晰度档位
     * @return 小写档位取值
     * @author Joker.X
     */
    fun xaiResolution(resolution: ImageGenResolution): String =
        if (resolution == ImageGenResolution.R_1K) "1k" else "2k"

    /**
     * 硅基流动按模型枚举尺寸映射 image_size。
     *
     * @param model 模型标识
     * @param aspectRatio 画面宽高比
     * @param resolution 清晰度档位
     * @return image_size 参数值
     * @author Joker.X
     */
    fun siliconFlowImageSize(
        model: String,
        aspectRatio: ImageGenAspectRatio,
        resolution: ImageGenResolution,
    ): String {
        val lower = model.trim().lowercase()
        if (lower.contains("flux.1-schnell") || lower.contains("flux-1-schnell")) {
            return when (aspectRatio) {
                ImageGenAspectRatio.AUTO, ImageGenAspectRatio.RATIO_1_1 -> "1024x1024"
                ImageGenAspectRatio.RATIO_16_9 -> "1024x576"
                ImageGenAspectRatio.RATIO_9_16 -> "720x1280"
                ImageGenAspectRatio.RATIO_4_3 -> "1024x768"
                ImageGenAspectRatio.RATIO_3_4 -> "768x1024"
                ImageGenAspectRatio.RATIO_3_2 -> "1024x768"
                ImageGenAspectRatio.RATIO_2_3 -> "960x1280"
            }
        }
        if (lower.contains("kolors")) {
            return when (aspectRatio) {
                ImageGenAspectRatio.AUTO, ImageGenAspectRatio.RATIO_1_1 -> "1024x1024"
                ImageGenAspectRatio.RATIO_16_9 -> "1024x1024"
                ImageGenAspectRatio.RATIO_9_16 -> "720x1280"
                ImageGenAspectRatio.RATIO_4_3 -> "1024x1024"
                ImageGenAspectRatio.RATIO_3_4 -> "768x1024"
                ImageGenAspectRatio.RATIO_3_2 -> "1024x1024"
                ImageGenAspectRatio.RATIO_2_3 -> "960x1280"
            }
        }
        val high = resolution != ImageGenResolution.R_1K
        return if (high) {
            when (aspectRatio) {
                ImageGenAspectRatio.AUTO, ImageGenAspectRatio.RATIO_1_1 -> "1328x1328"
                ImageGenAspectRatio.RATIO_16_9 -> "1664x928"
                ImageGenAspectRatio.RATIO_9_16 -> "928x1664"
                ImageGenAspectRatio.RATIO_4_3 -> "1472x1140"
                ImageGenAspectRatio.RATIO_3_4 -> "1140x1472"
                ImageGenAspectRatio.RATIO_3_2 -> "1584x1056"
                ImageGenAspectRatio.RATIO_2_3 -> "1056x1584"
            }
        } else {
            when (aspectRatio) {
                ImageGenAspectRatio.AUTO, ImageGenAspectRatio.RATIO_1_1 -> "1024x1024"
                ImageGenAspectRatio.RATIO_16_9 -> "1280x720"
                ImageGenAspectRatio.RATIO_9_16 -> "720x1280"
                ImageGenAspectRatio.RATIO_4_3 -> "1152x864"
                ImageGenAspectRatio.RATIO_3_4 -> "864x1152"
                ImageGenAspectRatio.RATIO_3_2 -> "1152x768"
                ImageGenAspectRatio.RATIO_2_3 -> "768x1152"
            }
        }
    }

    /**
     * 豆包 Seedream 的 size 参数。
     *
     * @param aspectRatio 画面宽高比
     * @param resolution 清晰度档位，按模型能力收敛
     * @param model 模型标识或接入点标识
     * @return size 参数值
     * @author Joker.X
     */
    fun doubaoSize(
        aspectRatio: ImageGenAspectRatio,
        resolution: ImageGenResolution,
        model: String,
    ): String {
        val effectiveRes = ImageGenModelCapability.resolve(ImageGenBackend.DOUBAO, model).clampResolution(resolution)
        if (aspectRatio == ImageGenAspectRatio.AUTO) {
            return effectiveRes.wireValue
        }
        return when (effectiveRes) {
            ImageGenResolution.R_1K -> when (aspectRatio) {
                ImageGenAspectRatio.RATIO_1_1 -> "1024x1024"
                ImageGenAspectRatio.RATIO_16_9 -> "1424x800"
                ImageGenAspectRatio.RATIO_9_16 -> "800x1424"
                ImageGenAspectRatio.RATIO_4_3 -> "1152x864"
                ImageGenAspectRatio.RATIO_3_4 -> "864x1152"
                ImageGenAspectRatio.RATIO_3_2 -> "1248x832"
                ImageGenAspectRatio.RATIO_2_3 -> "832x1248"
                ImageGenAspectRatio.AUTO -> "1K"
            }

            ImageGenResolution.R_2K -> when (aspectRatio) {
                ImageGenAspectRatio.RATIO_1_1 -> "2048x2048"
                ImageGenAspectRatio.RATIO_16_9 -> "2816x1584"
                ImageGenAspectRatio.RATIO_9_16 -> "1584x2816"
                ImageGenAspectRatio.RATIO_4_3 -> "2368x1776"
                ImageGenAspectRatio.RATIO_3_4 -> "1776x2368"
                ImageGenAspectRatio.RATIO_3_2 -> "2496x1664"
                ImageGenAspectRatio.RATIO_2_3 -> "1664x2496"
                ImageGenAspectRatio.AUTO -> "2K"
            }

            ImageGenResolution.R_4K -> when (aspectRatio) {
                ImageGenAspectRatio.RATIO_1_1 -> "4096x4096"
                ImageGenAspectRatio.RATIO_16_9 -> "5504x3040"
                ImageGenAspectRatio.RATIO_9_16 -> "3040x5504"
                ImageGenAspectRatio.RATIO_4_3 -> "4704x3520"
                ImageGenAspectRatio.RATIO_3_4 -> "3520x4704"
                ImageGenAspectRatio.RATIO_3_2 -> "4992x3328"
                ImageGenAspectRatio.RATIO_2_3 -> "3328x4992"
                ImageGenAspectRatio.AUTO -> "4K"
            }
        }
    }

    /**
     * 千问多模态接口的 size 参数。
     *
     * 文生图按档位与比例取枚举尺寸；编辑模式在自动比例下 1K 省略 size，2K 按参考图宽高比贴近总像素上限。
     *
     * @param aspectRatio 画面宽高比
     * @param resolution 清晰度档位
     * @param isEdit 是否带参考图编辑
     * @param referenceAspectRatio 参考图宽高比，未知时为 null
     * @return size 参数值，省略该参数时为 null
     * @author Joker.X
     */
    fun qwenSize(
        aspectRatio: ImageGenAspectRatio,
        resolution: ImageGenResolution,
        isEdit: Boolean,
        referenceAspectRatio: Float? = null,
    ): String? {
        if (aspectRatio == ImageGenAspectRatio.AUTO) {
            if (isEdit) {
                if (resolution == ImageGenResolution.R_1K) return null
                val refRatio = referenceAspectRatio?.takeIf { it.isFinite() && it > 0.1f } ?: return null
                val clampedRatio = refRatio.coerceIn(0.35f, 2.85f)
                // 目标总像素略低于上限，四舍五入到 16 的倍数后不超出容量约束。
                val targetPixels = 2000.0 * 2000.0
                val rawH = sqrt(targetPixels / clampedRatio.toDouble())
                val rawW = rawH * clampedRatio.toDouble()
                val w = (((rawW / 16.0).roundToInt()).coerceAtLeast(32) * 16).coerceIn(512, 3072)
                val h = (((rawH / 16.0).roundToInt()).coerceAtLeast(32) * 16).coerceIn(512, 3072)
                if (w.toLong() * h.toLong() in (512L * 512L)..(2048L * 2048L)) {
                    return "$w*$h"
                }
                return null
            }
            return if (resolution == ImageGenResolution.R_1K) "1024*1024" else "2048*2048"
        }
        val high = resolution != ImageGenResolution.R_1K
        return if (high) {
            when (aspectRatio) {
                ImageGenAspectRatio.RATIO_1_1 -> "2048*2048"
                ImageGenAspectRatio.RATIO_16_9 -> "2688*1536"
                ImageGenAspectRatio.RATIO_9_16 -> "1536*2688"
                ImageGenAspectRatio.RATIO_4_3 -> "2368*1728"
                ImageGenAspectRatio.RATIO_3_4 -> "1728*2368"
                ImageGenAspectRatio.RATIO_3_2 -> "1536*1024"
                ImageGenAspectRatio.RATIO_2_3 -> "1024*1536"
                ImageGenAspectRatio.AUTO -> null
            }
        } else {
            when (aspectRatio) {
                ImageGenAspectRatio.RATIO_1_1 -> "1024*1024"
                ImageGenAspectRatio.RATIO_16_9 -> "1280*720"
                ImageGenAspectRatio.RATIO_9_16 -> "720*1280"
                ImageGenAspectRatio.RATIO_4_3 -> "1280*960"
                ImageGenAspectRatio.RATIO_3_4 -> "960*1280"
                ImageGenAspectRatio.RATIO_3_2 -> "1152*768"
                ImageGenAspectRatio.RATIO_2_3 -> "768*1152"
                ImageGenAspectRatio.AUTO -> null
            }
        }
    }
}
