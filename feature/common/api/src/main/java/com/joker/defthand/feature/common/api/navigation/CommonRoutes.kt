package com.joker.defthand.feature.common.api.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Common 功能域路由。
 *
 * @author Joker.X
 */
object CommonRoutes {
    /** 关于页面路由。 */
    @Serializable
    data object About : NavKey

    /**
     * 协议与隐私政策页面路由。
     *
     * 正文由服务端参数配置下发，页面只负责渲染，文案更新无需发版。
     *
     * @param key 参数键，取值见 [CommonNavigator.USER_AGREEMENT_KEY] 与
     * [CommonNavigator.PRIVACY_POLICY_KEY]
     * @author Joker.X
     */
    @Serializable
    data class LegalDoc(
        val key: String,
    ) : NavKey

    /**
     * 图片查看页面路由。
     *
     * 路由只持有进程内的预览令牌，图片地址由
     * [com.joker.defthand.feature.common.api.image.ImageViewerPayloads] 按令牌暂存，
     * 避免大体积图片地址（例如图片 base64 编码后的 data URL）进入回退栈的序列化状态。
     *
     * @param token 图片预览令牌，由 [CommonNavigator.toImageViewer] 生成
     * @author Joker.X
     */
    @Serializable
    data class ImageViewer(
        val token: String,
    ) : NavKey
}
