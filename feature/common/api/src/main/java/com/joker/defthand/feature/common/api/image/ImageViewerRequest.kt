package com.joker.defthand.feature.common.api.image

/**
 * 一次图片查看请求。
 *
 * 图片地址只按进程内令牌暂存，不进入路由参数，避免大体积地址写入回退栈的序列化状态。
 *
 * @param images 图片地址列表，支持网络地址、本地文件路径、content URI 与 data URL
 * @param initialIndex 初始显示的图片下标，取值已收敛到有效范围
 * @param zoomFromThumbnail 紧凑缩略图使用图片缩放转场
 * @param sharedElementKeyPrefix 共享元素键前缀，为空时缩略图与查看页不做共享元素过渡
 * @author Joker.X
 */
data class ImageViewerRequest(
    val images: List<String>,
    val initialIndex: Int,
    val sharedElementKeyPrefix: String? = null,
    val zoomFromThumbnail: Boolean = false,
)
