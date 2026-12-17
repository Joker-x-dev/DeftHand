package com.joker.defthand.feature.ai.impl.runtime.imagegen

import com.joker.defthand.feature.ai.api.datastore.ImageGenAspectRatio
import com.joker.defthand.feature.ai.api.datastore.ImageGenResolution
import java.util.Base64

/**
 * 生图输入参考图。
 *
 * @param bytes 图片字节
 * @param mimeType 图片 MIME 类型
 * @param width 图片宽度，未知时为 0
 * @param height 图片高度，未知时为 0
 * @author Joker.X
 */
internal data class ImageGenInputImage(
    val bytes: ByteArray,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0,
) {
    /** 宽高比，尺寸未知时为 null。 */
    val aspectRatio: Float?
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else null

    /**
     * 编码为 Base64 文本。
     *
     * @return Base64 文本
     * @author Joker.X
     */
    fun toBase64(): String = Base64.getEncoder().encodeToString(bytes)

    /**
     * 编码为 data URL。
     *
     * @return data URL 文本
     * @author Joker.X
     */
    fun toDataUrl(): String = "data:$mimeType;base64,${toBase64()}"
}

/**
 * 单次生图请求。
 *
 * @param prompt 提示词
 * @param aspectRatio 画面宽高比
 * @param resolution 清晰度档位
 * @param count 期望张数
 * @param referenceImages 参考图列表，非空表示编辑
 * @author Joker.X
 */
internal data class ImageGenRequest(
    val prompt: String,
    val aspectRatio: ImageGenAspectRatio = ImageGenAspectRatio.AUTO,
    val resolution: ImageGenResolution = ImageGenResolution.R_1K,
    val count: Int = 1,
    val referenceImages: List<ImageGenInputImage> = emptyList(),
)

/**
 * 单张生图输出。
 *
 * @param bytes 图片字节
 * @param mimeType 图片 MIME 类型
 * @param revisedPrompt 服务端润色后的提示词，无该字段时为 null
 * @author Joker.X
 */
internal data class ImageGenOutputImage(
    val bytes: ByteArray,
    val mimeType: String,
    val revisedPrompt: String? = null,
)

/**
 * 生图请求或解析失败。
 *
 * 错误说明只包含受控码、提示文案与安全校验后的请求 ID，不透传上游原始正文。
 *
 * @param code 稳定错误码
 * @param message 面向用户的提示
 * @param httpCode HTTP 状态码，非 HTTP 错误时为 null
 * @author Joker.X
 */
internal class ImageGenException(
    val code: String,
    override val message: String,
    val httpCode: Int? = null,
) : RuntimeException(message)

/**
 * 生图调用的取消观察入口。
 *
 * 提供运行取消状态并登记活动中的 HTTP 调用，运行取消时由调用方主动取消底层请求。
 *
 * @param isCancelled 运行是否已取消
 * @param onCall 注册可取消的 HTTP 调用
 * @author Joker.X
 */
internal class ImageGenCancelScope(
    val isCancelled: () -> Boolean = { false },
    val onCall: (okhttp3.Call) -> Unit = {},
    val onCallFinished: (okhttp3.Call) -> Unit = {},
) {
    /**
     * 在检查点确认运行未取消。
     *
     * @throws ImageGenCancelledException 运行已取消时
     * @author Joker.X
     */
    fun throwIfCancelled() {
        if (isCancelled()) throw ImageGenCancelledException()
    }
}

/**
 * 生图调用被运行取消。
 *
 * @author Joker.X
 */
internal class ImageGenCancelledException : RuntimeException("生图已取消")
