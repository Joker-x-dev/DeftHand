package com.joker.defthand.feature.common.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseNetWorkViewModel
import com.joker.defthand.core.data.repository.ParamRepository
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.feature.common.api.navigation.CommonRoutes
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow

/**
 * 协议与隐私政策页面 ViewModel。
 *
 * 按路由下发的参数键拉取服务端富文本正文，正文更新无需发版。
 *
 * @param navKey 页面路由参数，携带参数键
 * @param paramRepository 系统参数仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = LegalDocViewModel.Factory::class)
class LegalDocViewModel @AssistedInject constructor(
    @Assisted private val navKey: CommonRoutes.LegalDoc,
    private val paramRepository: ParamRepository,
) : BaseNetWorkViewModel<String>() {

    /** 当前文档的参数键。 */
    val documentKey: String = navKey.key

    /** 失败提示由页面错误态展示，不额外弹 Toast。 */
    override val showErrorToast: Boolean = false

    init {
        executeRequest()
    }

    override fun requestApiFlow(): Flow<NetworkResponse<String>> =
        paramRepository.getRichText(documentKey)

    /**
     * 创建协议页面 ViewModel 的工厂。
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {
        /**
         * 创建协议页面 ViewModel。
         *
         * @param navKey 导航参数
         * @return 协议页面 ViewModel
         * @author Joker.X
         */
        fun create(navKey: CommonRoutes.LegalDoc): LegalDocViewModel
    }
}
