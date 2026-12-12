package com.joker.defthand.feature.ai.impl.viewmodel

import com.joker.defthand.feature.ai.api.R
import com.joker.defthand.feature.ai.api.model.LocalModel
import com.joker.defthand.feature.ai.api.repository.AiModelRepository
import com.joker.defthand.feature.ai.api.repository.LocalModelRepository
import com.joker.defthand.feature.ai.api.model.LocalModelStatus
import com.joker.defthand.feature.ai.impl.runtime.local.toLocalModel
import com.joker.defthand.core.model.request.PageRequest
import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseDbListViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.AppDialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.joker.defthand.feature.ai.api.R as AiRes

/**
 * 模型管理页-本地页签 ViewModel。
 *
 * 列表来自磁盘（已下载 + 导入，离线可用、不分页），由 Room 缓存清单与安装状态合并而来；
 * 模型库的分页拉取由模型在线下载页独立承载。
 *
 * @param modelRepository 端侧模型下载与存储仓库
 * @author Joker.X
 */
@HiltViewModel
class LocalModelTabViewModel @Inject constructor(
    private val modelRepository: LocalModelRepository,
    private val aiModelRepository: AiModelRepository,
) : BaseDbListViewModel<LocalModel>() {

    /** 各模型下载与安装状态。 */
    val statuses: StateFlow<Map<String, LocalModelStatus>> = modelRepository.statuses

    init {
        initLoad()
        // 已安装模型的记录可能来自旧版本，用网络清单刷新能力声明与上下文默认值。
        viewModelScope.launch {
            runCatching {
                aiModelRepository.getModelPage(PageRequest(page = 1, size = 50)).first()
            }.getOrNull()?.data?.list?.let { models ->
                modelRepository.syncCapabilities(models.map { model -> model.toLocalModel() })
            }
        }
    }

    /**
     * 已下载与已导入的本地模型，直接来自下载记录表。
     *
     * @return 本地模型列表 Flow
     * @author Joker.X
     */
    override fun requestDbData(): Flow<List<LocalModel>> = modelRepository.models

    /**
     * 删除本地模型（已下载或导入），删除前二次确认。
     *
     * @param model 本地模型
     * @author Joker.X
     */
    fun onDelete(model: LocalModel) {
        AppDialogState.confirm(
            title = AppDialogState.resolveString(AiRes.string.ai_model_delete_title),
            summary = AppDialogState.resolveString(AiRes.string.ai_model_delete_confirm, model.displayName),
            onConfirm = { modelRepository.delete(model) },
        )
    }

    /**
     * 通过直链添加并下载模型，名称从链接文件名推导。
     *
     * @param url 模型文件直链
     * @author Joker.X
     */
    fun onAddLink(url: String) {
        val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank { "model.litertlm" }
        modelRepository.download(
            LocalModel(
                id = fileName,
                displayName = fileName.substringBeforeLast('.'),
                modelId = "",
                fileName = fileName,
                commitHash = "",
                sizeBytes = 0L,
                minRamGb = 0,
                supportVision = false,
                description = AppRuntimeContext.application.getString(AiRes.string.ai_model_desc_link),
                downloadUrl = url,
            )
        )
    }
}
