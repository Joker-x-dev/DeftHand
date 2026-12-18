package com.joker.defthand.feature.ai.impl.state

/**
 * AI 生图图库页阶段。
 *
 * @author Joker.X
 */
internal sealed interface ImageGenGalleryUiState {
    /** 正在读取本地图片索引。 */
    data object Loading : ImageGenGalleryUiState

    /** 存在已生成图片。 */
    data object Success : ImageGenGalleryUiState

    /** 尚无已生成图片。 */
    data object Empty : ImageGenGalleryUiState

    /** 读取失败。 */
    data object Error : ImageGenGalleryUiState
}
