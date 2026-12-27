package com.joker.defthand.feature.common.api.image

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * 图片查看数据暂存测试。
 *
 * @author Joker.X
 */
class ImageViewerPayloadsTest {

    /** 暂存后能按令牌换回相同请求。 */
    @Test
    fun saveAndFindReturnSameRequest() {
        val images = listOf("https://example.com/a.png", "/data/user/0/b.jpg")
        val token = ImageViewerPayloads.save(images = images, initialIndex = 1)
        val request = ImageViewerPayloads.find(token)
        assertNotNull(request)
        assertEquals(images, request.images)
        assertEquals(1, request.initialIndex)
        assertEquals(false, request.zoomFromThumbnail)
    }

    /** 初始下标越界时收敛到有效范围。 */
    @Test
    fun initialIndexIsClampedIntoImageRange() {
        val beyond = ImageViewerPayloads.save(images = listOf("a"), initialIndex = 5)
        assertEquals(0, ImageViewerPayloads.find(beyond)?.initialIndex)

        val negative = ImageViewerPayloads.save(images = listOf("a", "b"), initialIndex = -3)
        assertEquals(0, ImageViewerPayloads.find(negative)?.initialIndex)
    }

    /** 共享元素前缀随请求一起暂存，查看页才能与缩略图匹配同一元素。 */
    @Test
    fun sharedElementPrefixIsStored() {
        val token = ImageViewerPayloads.save(
            images = listOf("data:image/png;base64,AAAA"),
            sharedElementKeyPrefix = "ai_chat_image_1",
            zoomFromThumbnail = true,
        )
        assertEquals(true, ImageViewerPayloads.find(token)?.zoomFromThumbnail)
        assertEquals(
            "ai_chat_image_1",
            ImageViewerPayloads.find(token)?.sharedElementKeyPrefix,
        )
    }

    /** 未知令牌返回空结果，由页面展示失效态。 */
    @Test
    fun unknownTokenReturnsNull() {
        assertNull(ImageViewerPayloads.find("missing"))
    }

    /** 超出上限后最旧一次请求被淘汰。 */
    @Test
    fun oldestRequestIsEvictedBeyondLimit() {
        val oldest = ImageViewerPayloads.save(images = listOf("oldest"))
        var newest = oldest
        repeat(8) { index ->
            newest = ImageViewerPayloads.save(images = listOf("image-" + index))
        }
        assertNull(ImageViewerPayloads.find(oldest))
        assertNotNull(ImageViewerPayloads.find(newest))
    }

    /** 翻页只转移来源容器，图片标识和其他图组保持独立。 */
    @Test
    fun returnTargetFollowsSelectedImage() {
        val paths = listOf("same", "same", "last")
        val first = ImagePreview(paths, "gallery", 0)
        val second = ImagePreview(paths, "gallery", 1)
        val other = ImagePreview(paths, "chat", 0)
        try {
            ImagePreview.updateReturnTarget("gallery", 1, 0)
            assertEquals("gallery#0", first.key)
            assertEquals(second.key, first.sourceKey)
            assertNull(second.sourceKey)
            assertEquals(other.key, other.sourceKey)
            ImagePreview.updateReturnTarget("gallery", 1, 2)
            assertEquals(first.key, first.sourceKey)
            assertEquals(second.key, ImagePreview(paths, "gallery", 2).sourceKey)
        } finally {
            ImagePreview.updateReturnTarget("gallery", 1, 1)
        }
        assertEquals(second.key, second.sourceKey)
    }
}
