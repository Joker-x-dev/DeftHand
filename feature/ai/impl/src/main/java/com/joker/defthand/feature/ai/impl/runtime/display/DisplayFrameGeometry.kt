package com.joker.defthand.feature.ai.impl.runtime.display

import android.view.Surface

/**
 * 虚拟屏画面的几何换算。
 *
 * ImageReader 缓冲始终是建屏时的物理尺寸，而应用按虚拟屏的显示方向排版：
 * 四分之一圈时逻辑宽高互换，缓冲内容也随系统顺时针旋转。所有取帧与预览都以此为基准，
 * 保证预览、截图和坐标换算都落在应用自己的逻辑坐标系里。
 *
 * @param bufferWidth 缓冲宽度
 * @param bufferHeight 缓冲高度
 * @param rotation 虚拟屏当前显示方向，取值为 [Surface.ROTATION_0] 到 [Surface.ROTATION_270]
 * @author Joker.X
 */
internal data class DisplayFrameGeometry(
    val bufferWidth: Int,
    val bufferHeight: Int,
    val rotation: Int,
) {

    /** 显示方向是否竖直，竖直时逻辑宽高互换。 */
    private val sideways: Boolean get() = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270

    /** 逻辑宽度。 */
    val width: Int get() = if (sideways) bufferHeight else bufferWidth

    /** 逻辑高度。 */
    val height: Int get() = if (sideways) bufferWidth else bufferHeight

    /**
     * 按最大宽度等比计算预览尺寸。
     *
     * @param maxWidth 预览最大宽度
     * @return 预览宽高
     * @author Joker.X
     */
    fun previewSize(maxWidth: Int): Pair<Int, Int> {
        // 缓冲尺寸非法时没有可用比例，退到最小可绘制尺寸，避免除零。
        if (this.width <= 0 || this.height <= 0) return 1 to 1
        val width = minOf(maxWidth, this.width).coerceAtLeast(1)
        val height = maxOf(1, (this.height.toLong() * width / this.width).toInt())
        return width to height
    }
}
