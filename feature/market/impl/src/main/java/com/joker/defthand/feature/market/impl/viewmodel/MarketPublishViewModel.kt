package com.joker.defthand.feature.market.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.data.repository.DictRepository
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.record.api.model.RecordMacroSource
import com.joker.defthand.core.model.request.MarketPublishRequest
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.record.api.state.RecordMacroState
import com.joker.defthand.feature.market.impl.state.MarketPublishFormData
import com.joker.defthand.feature.market.impl.state.MarketPublishUiState
import com.joker.defthand.feature.market.api.state.MarketShareState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 分享到市场页面 ViewModel。
 *
 * 方案正文来自分享入口写入的草稿，页面只编辑名称、简介与分类；
 * 提交成功后直接提示并关闭当前页面，方案进入审核流程，不再展示结果页。
 *
 * @param navKey 导航参数，携带方案类型
 * @param marketRepository 方案市场仓库
 * @param dictRepository 字典仓库
 * @author Joker.X
 */
@HiltViewModel(assistedFactory = MarketPublishViewModel.Factory::class)
class MarketPublishViewModel @AssistedInject constructor(
    @Assisted navKey: MarketRoutes.MarketPublish,
    private val marketRepository: MarketRepository,
    private val dictRepository: DictRepository,
) : BaseViewModel() {

    /** 待发布的方案草稿，创建时消费一次，之后不再变化。 */
    private val draft = MarketShareState.consume()

    private val _formData = MutableStateFlow(
        MarketPublishFormData(
            mode = draft?.mode ?: MarketMode.fromValue(navKey.mode),
            name = draft?.name.orEmpty(),
            summary = draft?.summary.orEmpty(),
        ),
    )

    /** 表单数据。 */
    val formData: StateFlow<MarketPublishFormData> = _formData.asStateFlow()

    private val _uiState = MutableStateFlow<MarketPublishUiState>(MarketPublishUiState.Success)

    /** 页面阶段状态。 */
    val uiState: StateFlow<MarketPublishUiState> = _uiState.asStateFlow()

    /** 是否缺少待发布的方案。 */
    private val _missing = MutableStateFlow(draft == null)

    /** 缺少的方案正文标记。 */
    val missing: StateFlow<Boolean> = _missing.asStateFlow()

    /** 是否正在提交。 */
    private val _submitting = MutableStateFlow(false)

    /** 提交中状态。 */
    val submitting: StateFlow<Boolean> = _submitting.asStateFlow()

    init {
        loadCategories()
    }

    /**
     * 读取市场分类字典。
     *
     * 分类只影响方案归类，加载失败不阻断发布，用户仍可在不选分类的情况下提交。
     *
     * @author Joker.X
     */
    private fun loadCategories() {
        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = dictRepository.getDictItems(DICT_MARKET_CATEGORY).asResult(),
            showToast = false,
            onData = { items -> _formData.update { it.copy(categories = items) } },
        )
    }

    /**
     * 修改方案名称。
     *
     * @param value 方案名称
     * @author Joker.X
     */
    fun onNameChange(value: String) {
        _formData.update { it.copy(name = value) }
    }

    /**
     * 修改方案简介。
     *
     * @param value 方案简介
     * @author Joker.X
     */
    fun onDescriptionChange(value: String) {
        _formData.update { it.copy(description = value) }
    }

    /**
     * 选择分类。
     *
     * @param index 分类在字典中的下标，越界时忽略
     * @author Joker.X
     */
    fun onCategorySelected(index: Int) {
        val item = _formData.value.categories.getOrNull(index) ?: return
        _formData.update { it.copy(category = item.name) }
    }

    /**
     * 提交方案审核。
     *
     * 名称未填写时直接提示，不发起请求；提交成功后关闭页面。
     *
     * @author Joker.X
     */
    fun submit() {
        val currentDraft = draft ?: return
        val form = _formData.value
        if (_submitting.value) return
        if (form.name.isBlank()) {
            AppSnackbar.show(MarketRes.string.market_publish_name_required)
            return
        }
        val request = MarketPublishRequest(
            name = form.name.trim(),
            description = form.description.trim().ifBlank { null },
            category = form.category,
            // 规模摘要只对规则方案有语义，录制方案的规模由服务端从步骤中统计。
            summary = if (currentDraft.mode == MarketMode.RULE) {
                currentDraft.summary.ifBlank { null }
            } else {
                null
            },
            content = currentDraft.content,
        )
        val requestFlow = if (currentDraft.mode == MarketMode.RULE) {
            marketRepository.publishRule(request)
        } else {
            marketRepository.publishRecord(request)
        }
        _submitting.value = true
        ResultHandler.handleResultWithData(
            scope = viewModelScope,
            flow = requestFlow.asResult(),
            onData = { plan ->
                applyRecordSource(currentDraft, plan)
                AppSnackbar.show(MarketRes.string.market_publish_success)
                navigateBack()
            },
            onFinally = { _submitting.value = false },
        )
    }

    /**
     * 回写录制方案的市场来源。
     *
     * 分享成功后发布接口返回方案 ID 与版本号，写入来源后本地宏即可按该版本检查更新；
     * 规则方案与缺少本地宏标识的分享不处理。
     *
     * @param draft 本次发布的方案草稿
     * @param plan 发布接口返回的方案
     * @author Joker.X
     */
    private fun applyRecordSource(draft: MarketShareState.Draft, plan: MarketPlan) {
        val macroId = draft.macroId ?: return
        if (draft.mode != MarketMode.RECORD) return
        RecordMacroState.setMacroSource(
            macroId = macroId,
            source = RecordMacroSource(
                planId = plan.id,
                version = plan.version,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * 分享到市场页面 ViewModel 工厂。
     *
     * @author Joker.X
     */
    @AssistedFactory
    interface Factory {

        /**
         * 创建分享到市场页面 ViewModel。
         *
         * @param navKey 导航参数
         * @return 分享到市场页面 ViewModel
         * @author Joker.X
         */
        fun create(navKey: MarketRoutes.MarketPublish): MarketPublishViewModel
    }

    private companion object {

        /** 市场分类字典类型键。 */
        const val DICT_MARKET_CATEGORY = "marketCategory"
    }
}
