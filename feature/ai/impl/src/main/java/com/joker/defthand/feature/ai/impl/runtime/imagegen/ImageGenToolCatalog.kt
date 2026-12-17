package com.joker.defthand.feature.ai.impl.runtime.imagegen

import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 生图与图像编辑统一工具声明。
 *
 * 仅在生图功能开启后进入模型工具目录；参数范围与运行时校验保持一致。
 *
 * @author Joker.X
 */
internal object ImageGenToolCatalog {

    /** 工具名。 */
    const val TOOL_NAME = "generate_image"

    /** 生图工具名集合。 */
    val names: Set<String> = setOf(TOOL_NAME)

    /** 面向模型的用途说明。 */
    const val DESCRIPTION =
        "使用用户已配置的 AI 生图模型根据提示词生成新图片，或基于参考图进行图像编辑与风格迁移。生成的图片会直接展示在聊天界面中，无需在回复中伪造图片链接。"

    /** 允许的画面宽高比取值。 */
    val ASPECT_RATIOS: List<String> = listOf("auto", "1:1", "16:9", "9:16", "4:3", "3:4", "3:2", "2:3")

    /** 允许的清晰度档位。 */
    val RESOLUTIONS: List<String> = listOf("1K", "2K", "4K")

    /**
     * 构造工具描述。
     *
     * @return OpenAI function 形态的工具描述
     * @author Joker.X
     */
    fun schema(): JsonObject = AgentToolSchema.function(
        name = TOOL_NAME,
        description = DESCRIPTION,
        parameters = AgentToolSchema.parameters(
            properties = linkedMapOf(
                "prompt" to AgentToolSchema.text(
                    "详细的图像生成或编辑提示词，描述主体、构图、风格、光影、氛围以及画面中需要精确渲染的文字内容。",
                ),
                "aspect_ratio" to AgentToolSchema.enumString(
                    "画面宽高比；未明确指定时传 auto 遵循用户默认设置。",
                    *ASPECT_RATIOS.toTypedArray(),
                ),
                "resolution" to AgentToolSchema.enumString(
                    "清晰度档位（可选）；未明确要求高分辨率时省略以遵循用户默认配置。",
                    *RESOLUTIONS.toTypedArray(),
                ),
                "count" to AgentToolSchema.integer("生成张数，默认 1，最多 4。", minimum = 1, maximum = 4),
                "reference_images" to buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject { put("type", "string") })
                    put(
                        "description",
                        "用于图生图、局部编辑或风格参考的图片列表（可选）。可传 \"latest_user_image\"（引用用户最近发送的图片）、\"latest_generated_image\"（引用本会话最近一次生成的图片）、已生成图片 ID（img_...）或本地图片绝对路径。",
                    )
                },
            ),
            required = listOf("prompt"),
        ),
    )
}
