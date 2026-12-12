package com.joker.defthand.feature.demo.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.feature.demo.api.navigation.DemoResult
import com.joker.defthand.feature.demo.api.navigation.DemoResultKey
import com.joker.defthand.core.navigation.popBackStackWithResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 结果回传示例页 ViewModel
 *
 * @author Joker.X
 */
@HiltViewModel
class NavigationResultViewModel @Inject constructor(
) : BaseViewModel() {
    /**
     * 回传结果并返回上一页
     *
     * @author Joker.X
     */
    fun sendResultAndBack() {
        popBackStackWithResult(
            DemoResultKey,
            DemoResult(id = 9527, message = "这是回传的结果")
        )
    }
}
