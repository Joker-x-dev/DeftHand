package com.joker.defthand.feature.demo.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.demo.api.navigation.DemoRoutes
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel

/**
 * 转场演示页 ViewModel
 *
 * @param navKey 导航参数
 */
@HiltViewModel(assistedFactory = MotionViewModel.Factory::class)
class MotionViewModel @AssistedInject constructor(
    @Assisted navKey: DemoRoutes.Motion
) : BaseViewModel() {
    /**
     * 当前展示的转场预设
     */
    val motion = navKey

    /**
     * 按导航参数创建页面状态
     */
    @AssistedFactory
    interface Factory {
        /**
         * 创建 ViewModel 实例
         *
         * @param navKey 导航参数
         * @return ViewModel 实例
         */
        fun create(navKey: DemoRoutes.Motion): MotionViewModel
    }
}
