package com.joker.defthand.feature.common.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.common.api.image.ImageViewerPayloads
import com.joker.defthand.feature.common.api.image.ImageViewerRequest
import com.joker.defthand.feature.common.api.navigation.CommonRoutes
import com.joker.defthand.feature.common.impl.state.ImageViewerUiState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel

/**
 * 图片查看页 ViewModel。
 *
 * 按路由令牌取回进程内暂存的图片地址，页面只负责渲染与手势；
 * 图片地址缺失时进入空态，由页面提示图片已失效。
 *
 * @param navKey 页面路由参数，携带预览令牌
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = ImageViewerViewModel.Factory::class)
class ImageViewerViewModel @AssistedInject constructor(
    @Assisted navKey: CommonRoutes.ImageViewer,
) : BaseViewModel() {

    /** 本次查看请求，令牌失效时为空。 */
    private val request: ImageViewerRequest? = ImageViewerPayloads.find(navKey.token)

    /** 页面阶段：没有图片地址时进入空态。 */
    val uiState: ImageViewerUiState =
        if (request == null || request.images.isEmpty()) {
            ImageViewerUiState.Empty
        } else {
            ImageViewerUiState.Ready
        }

    /** 待查看的图片地址列表。 */
    val images: List<String> = request?.images.orEmpty()

    /** 初始显示的图片下标。 */
    val initialIndex: Int = request?.initialIndex ?: 0

    /** 共享元素键前缀，为空时缩略图与查看页不做共享元素过渡。 */
    val sharedElementKeyPrefix: String? = request?.sharedElementKeyPrefix

    /**
     * 创建图片查看页 ViewModel 的工厂。
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {
        /**
         * 创建图片查看页 ViewModel。
         *
         * @param navKey 导航参数
         * @return 图片查看页 ViewModel
         * @author Joker.X
         */
        fun create(navKey: CommonRoutes.ImageViewer): ImageViewerViewModel
    }
}
