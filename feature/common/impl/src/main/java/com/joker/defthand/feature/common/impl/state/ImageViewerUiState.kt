package com.joker.defthand.feature.common.impl.state

/**
 * 图片查看页阶段。
 *
 * 只表达页面能否展示图片：图片地址在进程内暂存，令牌失效时没有可渲染内容。
 *
 * @author Joker.X
 */
sealed interface ImageViewerUiState {

    /** 图片地址已失效，例如进程被系统回收后暂存数据被释放。 */
    data object Empty : ImageViewerUiState

    /** 图片地址已就绪，可进入查看内容。 */
    data object Ready : ImageViewerUiState
}
