package com.joker.defthand.feature.common.impl.component.image

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import com.joker.defthand.core.ui.component.image.cachedDataUrlImage
import com.joker.defthand.core.ui.component.image.loadDataUrlImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 内联图片（data URL）的加载结果。
 *
 * @author Joker.X
 */
internal sealed interface InlineImageState {

    /** 正在解码。 */
    data object Loading : InlineImageState

    /** 解码完成。 */
    data class Loaded(val bitmap: ImageBitmap) : InlineImageState

    /** 数据非法或解码失败。 */
    data object Failed : InlineImageState
}

/** 图片解码后长边上限，避免全屏查看占用过多内存。 */
internal const val ImageDecodeMaxSize = 2048

/**
 * 记住一张内联图片的解码结果。
 *
 * 位图缓存由 Core 统一维护，缩略图已解码时首帧即可绘制，共享元素过渡不会出现空白目标；
 * 未命中缓存时在 IO 线程解码。
 *
 * @param location 图片 data URL
 * @return 当前加载状态
 * @author Joker.X
 */
@Composable
internal fun rememberInlineImage(location: String): InlineImageState {
    // 只读缓存命中时直接返回，避免首帧空白。
    val cached = remember(location) { cachedDataUrlImage(location) }
    if (cached != null) return InlineImageState.Loaded(cached)

    val state by produceState<InlineImageState>(
        initialValue = InlineImageState.Loading,
        key1 = location,
    ) {
        val bitmap = withContext(Dispatchers.IO) { loadDataUrlImage(location) }
        value = if (bitmap != null) {
            InlineImageState.Loaded(bitmap)
        } else {
            InlineImageState.Failed
        }
    }
    return state
}
