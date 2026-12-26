package com.joker.defthand.feature.market.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseFormViewModel
import com.joker.defthand.core.data.repository.DictRepository
import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.network.result.ResultHandler
import com.joker.defthand.core.result.asResult
import com.joker.defthand.core.ui.component.form.showFormFeedback
import com.joker.defthand.feature.market.api.R as MarketRes
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.feature.market.api.repository.MarketRepository
import com.joker.defthand.feature.market.api.state.MarketShareState
import com.joker.defthand.feature.market.impl.state.MarketPublishField
import com.joker.defthand.feature.market.impl.state.MarketPublishFormData
import com.joker.defthand.feature.market.impl.state.MarketPublishUiState
import com.joker.defthand.feature.market.impl.state.toRequest
import com.joker.defthand.feature.market.impl.state.validatePublish
import com.joker.defthand.feature.record.api.model.RecordMacroSource
import com.joker.defthand.feature.record.api.state.RecordMacroState
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
) : BaseFormViewModel<MarketPublishFormData, MarketPublishField, Int>(
    initial = MarketPublishFormData(mode = MarketMode.fromValue(navKey.mode)),
    validator = ::validatePublish,
) {
    /** 来源仅消费一次，编辑、重置和重试共用同一份正文。 */
    private val source = MarketShareState.consume()

    /** 无来源时仅展示缺省页。 */
    val uiState: StateFlow<MarketPublishUiState> = MutableStateFlow<MarketPublishUiState>(
        if (source == null) MarketPublishUiState.Missing else MarketPublishUiState.Success,
    ).asStateFlow()

    /** 字典更新不改变草稿基准。 */
    private val _categories = MutableStateFlow<List<DictItem>>(emptyList())

    /** 可选分类。 */
    val categories = _categories.asStateFlow()

    init {
        source?.let {
            form.load(MarketPublishFormData(mode = it.mode, name = it.name, summary = it.summary))
            loadCategories()
        }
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
            onData = { items -> _categories.value = items },
        )
    }

    /** @param value 方案名称 */
    fun onNameChange(value: String) = form.update(draft.value.copy(name = value))

    /** @param value 必填简介 */
    fun onDescriptionChange(value: String) = form.update(draft.value.copy(description = value))

    /** @param index 分类下标，首项清空分类 */
    fun onCategorySelected(index: Int) {
        val name = if (index == 0) null else categories.value.getOrNull(index - 1)?.name ?: return
        form.update(draft.value.copy(category = name))
    }

    /**
     * 提交审核并等待包含登录续期的请求完成。
     * @param snapshot 提交时冻结的草稿
     * @return 成功提交的表单基准
     */
    override suspend fun persist(snapshot: MarketPublishFormData): MarketPublishFormData {
        val currentDraft = checkNotNull(source)
        val request = snapshot.toRequest(currentDraft)
        val requestFlow = if (currentDraft.mode == MarketMode.RULE) {
            marketRepository.publishRule(request)
        } else {
            marketRepository.publishRecord(request)
        }
        var published: MarketPlan? = null
        // ResultHandler 在传入的作用域中启动子协程，等待其结束后才能解除保存锁。
        coroutineScope {
            ResultHandler.handleResultWithData(
                scope = this,
                flow = requestFlow.asResult(),
                showToast = false,
                onData = { published = it },
            )
        }
        applyRecordSource(currentDraft, checkNotNull(published))
        return snapshot
    }

    /** @param result 发布结果，失败时保留草稿供重试 */
    override fun onResult(result: Result<MarketPublishFormData>) {
        showFormFeedback(result, MarketRes.string.market_publish_success, MarketRes.string.api_market_publish_failed)
        if (result.isSuccess) navigateBack()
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
