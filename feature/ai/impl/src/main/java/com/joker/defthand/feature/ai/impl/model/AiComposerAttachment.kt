package com.joker.defthand.feature.ai.impl.model

import androidx.compose.runtime.Immutable
import com.joker.defthand.feature.ai.api.model.agent.ModelImage

/**
 * 输入栏待发送附件。
 *
 * 图片进入模型多模态输入；文件、文件夹与路径写入用户请求的附件清单，供模型按路径读取。
 *
 * @author Joker.X
 */
@Immutable
internal sealed interface AiComposerAttachment {

    /** 附件稳定标识。 */
    val id: String

    /** 附件展示名。 */
    val displayName: String

    /**
     * 图片附件。
     *
     * @param id 附件标识
     * @param displayName 展示名
     * @param dataUrl 图片 data URL
     * @param mimeType 图片 MIME 类型
     * @param bytes 图片字节数
     * @param width 图片宽度
     * @param height 图片高度
     * @author Joker.X
     */
    data class Image(
        override val id: String,
        override val displayName: String,
        val dataUrl: String,
        val mimeType: String,
        val bytes: Int,
        val width: Int? = null,
        val height: Int? = null,
    ) : AiComposerAttachment {

        /**
         * 转换为模型图片输入。
         *
         * @return 模型图片
         * @author Joker.X
         */
        fun toModelImage(): ModelImage = ModelImage(
            reference = dataUrl,
            mimeType = mimeType,
            bytes = bytes,
            width = width,
            height = height,
            source = SOURCE,
            preserveOriginal = true,
        )

        private companion object {
            /** 图片来源标记。 */
            const val SOURCE = "composer"
        }
    }

    /**
     * 文件附件。
     *
     * @param id 附件标识
     * @param displayName 展示名
     * @param reference URI 或路径
     * @author Joker.X
     */
    data class File(
        override val id: String,
        override val displayName: String,
        val reference: String,
    ) : AiComposerAttachment

    /**
     * 文件夹附件。
     *
     * @param id 附件标识
     * @param displayName 展示名
     * @param reference URI 或路径
     * @author Joker.X
     */
    data class Folder(
        override val id: String,
        override val displayName: String,
        val reference: String,
    ) : AiComposerAttachment

    /**
     * 手动输入的路径附件。
     *
     * @param id 附件标识
     * @param displayName 展示名
     * @param path 绝对路径
     * @author Joker.X
     */
    data class Path(
        override val id: String,
        override val displayName: String,
        val path: String,
    ) : AiComposerAttachment
}

/**
 * 提取图片附件。
 *
 * @return 模型图片列表
 * @author Joker.X
 */
internal fun List<AiComposerAttachment>.toModelImages(): List<ModelImage> =
    filterIsInstance<AiComposerAttachment.Image>().map { image -> image.toModelImage() }

/**
 * 把非图片附件写入用户请求正文。
 *
 * 文件与文件夹以引用清单交给模型，由文件工具按路径读取，避免把大段内容直接塞进请求。
 *
 * @param prompt 用户原始请求
 * @return 追加附件清单后的请求正文
 * @author Joker.X
 */
internal fun List<AiComposerAttachment>.withPrompt(prompt: String): String {
    val references = filterNot { attachment -> attachment is AiComposerAttachment.Image }
    if (references.isEmpty()) return prompt
    return buildString {
        append(prompt)
        append("\n\n附件：")
        references.forEach { attachment ->
            append("\n- ")
            append(attachment.displayName)
            append("：")
            append(
                when (attachment) {
                    is AiComposerAttachment.File -> attachment.reference
                    is AiComposerAttachment.Folder -> attachment.reference
                    is AiComposerAttachment.Path -> attachment.path
                    is AiComposerAttachment.Image -> attachment.dataUrl
                },
            )
        }
    }
}
