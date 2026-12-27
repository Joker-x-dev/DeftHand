package com.joker.defthand.feature.common.api.image

import androidx.compose.runtime.mutableStateMapOf
import com.joker.defthand.feature.common.api.navigation.CommonNavigator

/**
 * 绑定缩略图与查看页，确保点击下标和转场标识来自同一组图片。
 * @param images 当前图组的有序地址列表
 * @param prefix 图组在来源页面的稳定标识
 * @param index 被点击的图片下标
 * @param zoomFromThumbnail 紧凑缩略图使用图片缩放转场
 */
class ImagePreview(
    private val images: List<String>,
    private val prefix: String,
    private val index: Int = 0,
    private val zoomFromThumbnail: Boolean = false,
) {
    /** 当前缩略图对应的图片地址。 */
    val location: String = images[index]

    /** 缩略图与全屏图片共用的标识。 */
    val key: String = imagePreviewSharedElementKey(prefix, index)

    /** 容器使用入栈时的标识，翻页后把该标识交给当前缩略图。 */
    val sourceKey: String?
        get() {
            val target = returnTargets[prefix] ?: return key
            return when (index) {
                target.current -> imagePreviewSharedElementKey(prefix, target.initial)
                target.initial -> null
                else -> key
            }
        }

    /** 从绑定的缩略图打开公共查看页。 */
    fun open() {
        CommonNavigator.toImageViewer(images, index, prefix, zoomFromThumbnail)
    }

    /** 图片查看页存活期间的回落目标，不持有图片或页面引用。 */
    companion object {
        /** 仅保存离开初始图片的活动图组。 */
        private val returnTargets = mutableStateMapOf<String, ReturnTarget>()

        /**
         * 同步查看页与来源容器的位置，回到首图或退出页面时清理。
         * @param prefix 图组标识
         * @param initial 入栈时的图片下标
         * @param current 当前图片下标
         */
        fun updateReturnTarget(prefix: String, initial: Int, current: Int) {
            if (current == initial) returnTargets.remove(prefix)
            else returnTargets[prefix] = ReturnTarget(initial, current)
        }
    }

    /**
     * 导航容器与当前图片的下标对应关系。
     * @property initial 入栈图片下标
     * @property current 当前图片下标
     */
    private data class ReturnTarget(val initial: Int, val current: Int)
}
