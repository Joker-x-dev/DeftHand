package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 观察截图的编码尺寸换算。
 *
 * 截图由 `ScreenImageEncoder` 按最长边 1080 等比降采样后编码为 JPEG，仅返回 Base64 文本；
 * 坐标空间 `screenshot` 需要编码后的真实像素尺寸才能把模型给出的坐标还原到屏幕。
 * 换算规则与感知层保持一致，感知层不作为本工具层的可修改依赖，因此在此按同一规则计算。
 *
 * @author Joker.X
 */
internal object AgentScreenshotGeometry {

    /** 编码后图片的最长边上限，与 `ScreenImageEncoder` 一致。 */
    const val MAX_LONG_SIDE = 1080

    /**
     * 计算编码后的图片尺寸。
     *
     * @param width 原始截图宽度
     * @param height 原始截图高度
     * @return 编码后的像素尺寸，原始尺寸无效时为 null
     * @author Joker.X
     */
    fun encodedSize(width: Int, height: Int): AgentToolSize? {
        if (width <= 0 || height <= 0) return null
        val longest = maxOf(width, height)
        if (longest <= MAX_LONG_SIDE) return AgentToolSize(width, height)
        val scale = MAX_LONG_SIDE.toFloat() / longest
        return AgentToolSize(
            width = (width * scale).toInt().coerceAtLeast(1),
            height = (height * scale).toInt().coerceAtLeast(1),
        )
    }
}
