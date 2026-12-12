package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.core.base.viewmodel.BaseNetWorkListViewModel
import com.joker.defthand.core.model.network.NetworkPageData
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.model.request.PageRequest
import com.joker.defthand.feature.ai.api.model.AiModel
import com.joker.defthand.feature.ai.api.model.LocalModelStatus
import com.joker.defthand.feature.ai.api.repository.AiModelRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.impl.runtime.local.toLocalModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * 模型在线下载页 ViewModel。
 *
 * 独立承载后端模型库的分页拉取（复用分页基类），与本地页签的磁盘列表互不影响。
 *
 * @param aiModelRepository AI 模型网络仓库
 * @param modelRepository 端侧模型下载与存储仓库
 * @author Joker.X
 */
@HiltViewModel
class ModelDownloadViewModel @Inject constructor(
    private val aiModelRepository: AiModelRepository,
    private val modelRepository: LocalModelRepository,
) : BaseNetWorkListViewModel<AiModel>() {

    /** 模型库数量较少，单页拉取全部。 */
    override val pageSize: Int get() = 50

    /** 各模型下载与安装状态，用于列表判断是否已安装。 */
    val statuses: StateFlow<Map<String, LocalModelStatus>> = modelRepository.statuses

    init {
        initLoad()
    }

    /**
     * 获取模型库分页数据流。
     *
     * @return 模型分页数据流
     * @author Joker.X
     */
    override fun requestListData(): Flow<NetworkResponse<NetworkPageData<AiModel>>> {
        return aiModelRepository.getModelPage(
            PageRequest(
                page = currentPage,
                size = pageSize,
            )
        )
    }

    /**
     * 处理加载成功：后端清单只在列表展示，不做本地持久化。
     *
     * @param data 网络返回的分页数据
     * @author Joker.X
     */
    override fun handleSuccess(data: NetworkPageData<AiModel>?) {
        super.handleSuccess(data)
        // 拉取到模型库时顺带刷新已安装模型的能力声明，避免旧记录缺少思考/Agent 能力。
        data?.list?.let { models ->
            modelRepository.syncCapabilities(models.map { model -> model.toLocalModel() })
        }
    }

    /**
     * 下载模型库中的模型。
     *
     * @param model 模型
     * @author Joker.X
     */
    fun onDownload(model: AiModel) = modelRepository.download(model.toLocalModel())
}
