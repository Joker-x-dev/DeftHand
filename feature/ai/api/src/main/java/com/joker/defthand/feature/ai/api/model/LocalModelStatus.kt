package com.joker.defthand.feature.ai.api.model

/**
 * 单个端侧模型的下载与安装状态。
 *
 * @param installed 是否已安装到本地
 * @param downloading 是否正在下载
 * @param receivedBytes 已接收字节
 * @param totalBytes 总字节
 * @param error 失败原因，非空表示最近一次下载失败
 * @author Joker.X
 */
data class LocalModelStatus(
    val installed: Boolean = false,
    val downloading: Boolean = false,
    val receivedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null,
) {
    /** 下载进度，0..1。 */
    val progress: Float
        get() = if (totalBytes > 0L) {
            (receivedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
        } else {
            0f
        }
}
