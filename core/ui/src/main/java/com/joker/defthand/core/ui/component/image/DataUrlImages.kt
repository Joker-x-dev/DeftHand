package com.joker.defthand.core.ui.component.image

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** data URL 图片前缀。 */
private const val DataUrlImagePrefix = "data:image/"

/** 解码后长边上限，避免多张大图同时驻留占用内存。 */
const val DATA_URL_IMAGE_MAX_SIZE = 2048

/** 已解码图片的缓存预算：48MB，按位图字节数计量。 */
private const val DataUrlImageCacheBytes = 48 * 1024 * 1024

/** 单个像素占用的字节数，ARGB_8888 位图为 4。 */
private const val BYTES_PER_PIXEL = 4

/** 已解码 data URL 图片缓存，缩略图与全屏查看共用同一份位图。 */
private val dataUrlImageCache = object : LruCache<String, ImageBitmap>(DataUrlImageCacheBytes) {

    /**
     * 计算条目权重。
     *
     * @param key 图片地址
     * @param value 已解码位图
     * @return 位图占用的近似字节数
     * @author Joker.X
     */
    override fun sizeOf(key: String, value: ImageBitmap): Int =
        (value.width * value.height * BYTES_PER_PIXEL).coerceAtLeast(1)
}

/**
 * 判断图片地址是否为 data URL。
 *
 * @param location 图片地址
 * @return 地址内联了图片数据时返回 true
 * @author Joker.X
 */
fun isDataUrlImage(location: String): Boolean =
    location.startsWith(DataUrlImagePrefix, ignoreCase = true)

/**
 * 读取已解码的 data URL 图片。
 *
 * 只读缓存，不做解码，供需要首帧立即绘制的场景判断是否命中。
 *
 * @param location 图片 data URL
 * @return 缓存中的位图，未命中时为 null
 * @author Joker.X
 */
fun cachedDataUrlImage(location: String): ImageBitmap? = dataUrlImageCache.get(location)

/**
 * 解码 data URL 图片并写入缓存。
 *
 * 解码在主线程完成，调用方应只在图片较小时直接调用；大图应先放到 IO 线程。
 *
 * @param location 图片 data URL
 * @return 解码后的位图，数据非法、解码失败或地址不是 data URL 时为 null
 * @author Joker.X
 */
fun loadDataUrlImage(location: String): ImageBitmap? =
    cachedDataUrlImage(location) ?: decodeDataUrlImage(location)?.also { bitmap ->
        dataUrlImageCache.put(location, bitmap)
    }

/**
 * 记住一张 data URL 图片的解码结果。
 *
 * 地址作为键：列表反复滚动、缩略图与查看页之间切换时复用同一份位图。
 *
 * @param location 图片 data URL
 * @return 解码后的位图，解码失败时为 null
 * @author Joker.X
 */
@Composable
fun rememberDataUrlImage(location: String): ImageBitmap? =
    remember(location) { loadDataUrlImage(location) }

/**
 * 解码 data URL 图片。
 *
 * 按长边逐级降采样，直到不超过 [DATA_URL_IMAGE_MAX_SIZE]。
 *
 * @param location 图片 data URL
 * @return 解码后的位图，数据非法或解码失败时为 null
 * @author Joker.X
 */
private fun decodeDataUrlImage(location: String): ImageBitmap? = runCatching {
    val base64 = location.substringAfter("base64,", "")
    if (base64.isBlank()) return@runCatching null
    val bytes = Base64.decode(base64, Base64.NO_WRAP)
    if (bytes.isEmpty()) return@runCatching null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val longestSide = maxOf(bounds.outWidth, bounds.outHeight)
    var sampleSize = 1
    while (longestSide / (sampleSize * 2) >= DATA_URL_IMAGE_MAX_SIZE) {
        sampleSize *= 2
    }
    BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sampleSize },
    )?.asImageBitmap()
}.getOrNull()
