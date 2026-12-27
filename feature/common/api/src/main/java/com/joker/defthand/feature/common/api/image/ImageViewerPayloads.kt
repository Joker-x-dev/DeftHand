package com.joker.defthand.feature.common.api.image

import java.util.UUID

/**
 * 图片查看页的数据暂存。
 *
 * 图片地址只保存在进程内存中并按令牌查找，路由仅携带令牌：
 * 图片地址可能是多兆字节的 data URL，直接写入路由会撑大回退栈的序列化状态。
 * 进程被系统回收后令牌失效，查看页按「图片已失效」处理，不抛异常。
 *
 * @author Joker.X
 */
object ImageViewerPayloads {

    /** 最多保留的暂存请求数量，超出后按写入顺序淘汰最旧一条。 */
    private const val MAX_PENDING_REQUESTS = 8

    /** 令牌到预览请求的映射，按写入顺序淘汰。 */
    private val pendingRequests = LinkedHashMap<String, ImageViewerRequest>()

    /**
     * 暂存一次图片查看请求。
     *
     * @param images 图片地址列表
     * @param initialIndex 初始显示的图片下标
     * @param zoomFromThumbnail 紧凑缩略图使用图片缩放转场
     * @param sharedElementKeyPrefix 共享元素键前缀，为空时不做共享元素过渡
     * @return 预览令牌，可在 [find] 中换回请求
     * @author Joker.X
     */
    fun save(
        images: List<String>,
        initialIndex: Int = 0,
        sharedElementKeyPrefix: String? = null,
        zoomFromThumbnail: Boolean = false,
    ): String {
        val request = ImageViewerRequest(
            images = images,
            initialIndex = initialIndex.coerceIn(0, images.lastIndex.coerceAtLeast(0)),
            sharedElementKeyPrefix = sharedElementKeyPrefix,
            zoomFromThumbnail = zoomFromThumbnail,
        )
        val token = UUID.randomUUID().toString()
        synchronized(pendingRequests) {
            pendingRequests[token] = request
            // 旧请求不再有页面读取，淘汰最旧条目避免内存无限增长。
            while (pendingRequests.size > MAX_PENDING_REQUESTS) {
                pendingRequests.remove(pendingRequests.keys.first())
            }
        }
        return token
    }

    /**
     * 按令牌读取图片查看请求。
     *
     * @param token 预览令牌
     * @return 暂存的请求，令牌已失效时为 null
     * @author Joker.X
     */
    fun find(token: String): ImageViewerRequest? = synchronized(pendingRequests) {
        pendingRequests[token]
    }
}
