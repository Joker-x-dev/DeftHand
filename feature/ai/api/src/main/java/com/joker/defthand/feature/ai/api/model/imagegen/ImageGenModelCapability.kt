package com.joker.defthand.feature.ai.api.model.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenBackend
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution

/**
 * 单个生图模型的能力规格。
 *
 * 设置页可选档位、试画与工具执行共用同一份规格，避免界面允许的档位被接口拒绝或静默降级。
 *
 * @param supportedResolutions 模型支持的清晰度档位，按优先级排列
 * @param sendsResolutionParam 是否向服务端显式发送清晰度参数
 * @param maxReferenceImages 单次请求允许的最大参考图数量
 * @param supportsEdit 是否支持参考图编辑
 * @param deprecationNotice 模型下线提示，无提示时为 null
 * @param resolutionIsQualityTier 清晰度档位是否表达画质（标准/高清）而非像素倍率
 * @author Joker.X
 */
data class ImageGenModelCapability(
    val supportedResolutions: List<ImageGenResolution>,
    val sendsResolutionParam: Boolean = true,
    val maxReferenceImages: Int = 8,
    val supportsEdit: Boolean = true,
    val deprecationNotice: String? = null,
    val resolutionIsQualityTier: Boolean = false,
) {

    /**
     * 把请求档位收敛到模型支持的档位。
     *
     * @param requested 请求的档位
     * @return 支持该档位时原样返回，否则取首个支持档位
     * @author Joker.X
     */
    fun clampResolution(requested: ImageGenResolution): ImageGenResolution =
        if (requested in supportedResolutions) requested else supportedResolutions.first()

    companion object {
        /** OpenAI 官方已下线模型的提示文案。 */
        private const val OPEN_AI_RETIRED_NOTICE =
            "OpenAI 官方已下线 gpt-image-1，请改用 gpt-image-2.6-flare / gpt-image-2.5-flare 或 gpt-image-1.5"

        /**
         * 按渠道、模型与接口地址解析能力规格。
         *
         * @param backend 生图渠道
         * @param model 模型标识或接入点标识
         * @param baseUrl 实际请求的接口地址，用于识别官方端点
         * @return 能力规格
         * @author Joker.X
         */
        fun resolve(
            backend: ImageGenBackend,
            model: String,
            baseUrl: String = "",
        ): ImageGenModelCapability {
            val lower = model.trim().lowercase()
            return when (backend) {
                ImageGenBackend.GEMINI -> when {
                    lower.contains("3.1-flash-lite") || lower.contains("flash-lite-image") ->
                        ImageGenModelCapability(
                            supportedResolutions = listOf(ImageGenResolution.R_1K),
                            sendsResolutionParam = true,
                            maxReferenceImages = 1,
                            supportsEdit = true,
                        )

                    lower.contains("gemini-2.5") ->
                        ImageGenModelCapability(
                            supportedResolutions = listOf(ImageGenResolution.R_1K),
                            sendsResolutionParam = false,
                            maxReferenceImages = 3,
                            supportsEdit = true,
                        )

                    else -> ImageGenModelCapability(
                        supportedResolutions = listOf(
                            ImageGenResolution.R_1K,
                            ImageGenResolution.R_2K,
                            ImageGenResolution.R_4K,
                        ),
                        sendsResolutionParam = true,
                        maxReferenceImages = 14,
                        supportsEdit = true,
                    )
                }

                ImageGenBackend.OPENAI_COMPATIBLE -> {
                    val isOfficialOpenAi = baseUrl.isBlank() || baseUrl.contains("api.openai.com", ignoreCase = true)
                    val notice = if (isOfficialOpenAi && lower == "gpt-image-1") OPEN_AI_RETIRED_NOTICE else null
                    ImageGenModelCapability(
                        supportedResolutions = listOf(ImageGenResolution.R_1K, ImageGenResolution.R_2K),
                        sendsResolutionParam = false,
                        maxReferenceImages = 8,
                        supportsEdit = true,
                        deprecationNotice = notice,
                        resolutionIsQualityTier = lower.startsWith("gpt-image"),
                    )
                }

                ImageGenBackend.XAI -> ImageGenModelCapability(
                    supportedResolutions = listOf(ImageGenResolution.R_1K, ImageGenResolution.R_2K),
                    sendsResolutionParam = true,
                    maxReferenceImages = 5,
                    supportsEdit = true,
                )

                ImageGenBackend.DOUBAO -> when {
                    lower.contains("5-5") || lower.contains("5.5") ||
                        lower.contains("5-0-pro") || lower.contains("5.0-pro") ||
                        lower.contains("5-0-flash") || lower.contains("5.0-flash") ->
                        ImageGenModelCapability(
                            supportedResolutions = listOf(ImageGenResolution.R_1K, ImageGenResolution.R_2K),
                            sendsResolutionParam = true,
                            maxReferenceImages = 10,
                            supportsEdit = true,
                        )

                    lower.contains("5-0-lite") || lower.contains("5.0-lite") ||
                        lower.contains("5-0-2601") ||
                        lower.contains("4-5") || lower.contains("4.5") ->
                        ImageGenModelCapability(
                            supportedResolutions = listOf(ImageGenResolution.R_2K, ImageGenResolution.R_4K),
                            sendsResolutionParam = true,
                            maxReferenceImages = 14,
                            supportsEdit = true,
                        )

                    else -> ImageGenModelCapability(
                        supportedResolutions = listOf(
                            ImageGenResolution.R_1K,
                            ImageGenResolution.R_2K,
                            ImageGenResolution.R_4K,
                        ),
                        sendsResolutionParam = true,
                        maxReferenceImages = 10,
                        supportsEdit = true,
                    )
                }

                ImageGenBackend.QWEN -> ImageGenModelCapability(
                    supportedResolutions = listOf(ImageGenResolution.R_1K, ImageGenResolution.R_2K),
                    sendsResolutionParam = true,
                    maxReferenceImages = 3,
                    supportsEdit = true,
                )

                ImageGenBackend.SILICONFLOW -> {
                    val isSchnell = lower.contains("flux.1-schnell") || lower.contains("flux-1-schnell")
                    val isKolors = lower.contains("kolors")
                    val supportsEdit = lower.contains("edit") || lower.contains("kontext") || lower.contains("img2img")
                    ImageGenModelCapability(
                        // 极速与高性价比模型仅支持官方 1K 枚举尺寸，其余模型支持 1K 与推荐高分辨率档。
                        supportedResolutions = if (isSchnell || isKolors) {
                            listOf(ImageGenResolution.R_1K)
                        } else {
                            listOf(ImageGenResolution.R_1K, ImageGenResolution.R_2K)
                        },
                        sendsResolutionParam = true,
                        maxReferenceImages = if (supportsEdit) 1 else 0,
                        supportsEdit = supportsEdit,
                    )
                }
            }
        }
    }
}
