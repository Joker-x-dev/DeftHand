package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * read_image 工具参数。
 *
 * 路径接受文件系统绝对路径、file URI 与已授权的 content URI（如系统相册）。
 *
 * @param path 图片路径或 URI
 * @author Joker.X
 */
@Serializable
internal data class ReadImageArguments(
    @SerialName("path") val path: String,
)

/**
 * 读取图片工具执行器。
 *
 * 文件路径先经文件沙箱校验，content URI 的授权由系统约束；图片经附件通道降采样与转码后作为视觉输入返回。
 * 结果标记为敏感，原始路径与图片内容不写入持久会话与日志。
 *
 * @param sandbox 文件访问沙箱
 * @param images 图片附件通道
 * @author Joker.X
 */
internal class ReadImageToolHandler(
    private val sandbox: AgentFileSandbox,
    private val images: AgentImageAttachmentSource,
) : AgentToolHandler<ReadImageArguments>(
    name = NAME,
    argumentsSerializer = ReadImageArguments.serializer(),
) {

    /**
     * 执行图片读取。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: ReadImageArguments): AgentToolOutcome {
        val reference = arguments.path.trim()
        if (reference.isEmpty()) {
            return AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_PATH, "图片路径不能为空。")
        }
        val resolved = try {
            when {
                reference.startsWith(CONTENT_SCHEME) -> reference
                reference.startsWith(FILE_SCHEME) -> sandbox.resolve(reference.removePrefix(FILE_SCHEME)).absolutePath
                reference.contains(SCHEME_SEPARATOR) -> return AgentToolOutcome.failure(
                    AgentToolErrorCodes.IMAGE_PATH_DENIED,
                    "只接受绝对图片路径、file URI 或系统相册 content URI。",
                )

                else -> sandbox.resolve(reference).absolutePath
            }
        } catch (failure: AgentFileToolException) {
            return AgentToolOutcome.failure(AgentToolErrorCodes.IMAGE_PATH_DENIED, failure.message.orEmpty())
        }
        return when (val attachment = images.read(resolved)) {
            is AgentImageAttachment.Attached -> AgentToolOutcome.success(
                sensitive = true,
                images = listOf(attachment.image),
            ) {
                put("path", reference)
                put("image_attached", true)
                put("mime_type", attachment.image.mimeType)
                put("bytes", attachment.image.bytes)
                attachment.image.width?.let { width -> put("width", width) }
                attachment.image.height?.let { height -> put("height", height) }
                put("note", NOTE_VISION)
            }

            AgentImageAttachment.TooLarge -> AgentToolOutcome.failure(
                AgentToolErrorCodes.IMAGE_TOO_LARGE,
                "图片超过视觉输入上限；改用更小的图片或先压缩。",
            )

            AgentImageAttachment.Unsupported -> AgentToolOutcome.failure(
                AgentToolErrorCodes.IMAGE_UNSUPPORTED,
                "文件不是可识别的图片；确认路径指向图片文件。",
            )

            AgentImageAttachment.Unavailable -> AgentToolOutcome.failure(
                AgentToolErrorCodes.IMAGE_UNAVAILABLE,
                "图片当前不可读；确认文件存在且未被移动。",
            )

            AgentImageAttachment.AccessDenied -> AgentToolOutcome.failure(
                AgentToolErrorCodes.IMAGE_ACCESS_DENIED,
                "图片读取未获授权；请用户重新选择图片或授予读取权限。",
            )
        }
    }

    /** 工具名与来源前缀。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "read_image"

        /** content URI 前缀。 */
        const val CONTENT_SCHEME = "content://"

        /** file URI 前缀。 */
        const val FILE_SCHEME = "file://"

        /** URI 方案分隔符。 */
        const val SCHEME_SEPARATOR = "://"

        /** 附加说明。 */
        const val NOTE_VISION = "图片已作为视觉输入附加；同一轮不要重复读取同一张图片。"
    }
}
