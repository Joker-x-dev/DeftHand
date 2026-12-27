package com.joker.defthand.feature.common.api.navigation

import com.joker.defthand.core.navigation.navigate
import com.joker.defthand.feature.common.api.image.ImageViewerPayloads

/**
 * Common 功能域导航入口。
 *
 * @author Joker.X
 */
object CommonNavigator {

    /** 用户协议参数键。 */
    const val USER_AGREEMENT_KEY = "user_agreement"

    /** 隐私政策参数键。 */
    const val PRIVACY_POLICY_KEY = "privacy_policy"

    /**
     * 打开关于页面。
     *
     * @author Joker.X
     */
    fun toAbout() {
        navigate(CommonRoutes.About)
    }

    /**
     * 打开协议与隐私政策页面。
     *
     * @param key 参数键，取 [USER_AGREEMENT_KEY] 或 [PRIVACY_POLICY_KEY]
     * @author Joker.X
     */
    fun toLegalDoc(key: String) {
        navigate(CommonRoutes.LegalDoc(key = key))
    }

    /**
     * 打开图片查看页面。
     *
     * 图片地址按进程内令牌暂存后再跳转，调用方只需提供地址本身；
     * 空列表不会产生任何跳转。
     *
     * @param images 图片地址列表，支持网络地址、本地文件路径、content URI 与 data URL
     * @param initialIndex 初始显示的图片下标，越界时收敛到有效范围
     * @param zoomFromThumbnail 紧凑缩略图使用图片缩放转场
     * @param sharedElementKeyPrefix 共享元素键前缀，缩略图用
     * [com.joker.defthand.feature.common.api.image.imagePreviewSharedElementKey] 生成同组键；
     * 为空时不做共享元素过渡
     * @author Joker.X
     */
    fun toImageViewer(
        images: List<String>,
        initialIndex: Int = 0,
        sharedElementKeyPrefix: String? = null,
        zoomFromThumbnail: Boolean = false,
    ) {
        if (images.isEmpty()) return
        val token = ImageViewerPayloads.save(
            images = images,
            initialIndex = initialIndex,
            sharedElementKeyPrefix = sharedElementKeyPrefix,
            zoomFromThumbnail = zoomFromThumbnail,
        )
        navigate(CommonRoutes.ImageViewer(token = token))
    }
}
