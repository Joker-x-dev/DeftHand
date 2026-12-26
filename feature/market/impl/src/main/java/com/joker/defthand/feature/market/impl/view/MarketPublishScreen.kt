package com.joker.defthand.feature.market.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormItems
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.market.api.R as MarketRes
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.feature.market.impl.state.MarketPublishField
import com.joker.defthand.feature.market.impl.state.MarketPublishFormData
import com.joker.defthand.feature.market.impl.state.MarketPublishUiState
import com.joker.defthand.feature.market.impl.viewmodel.MarketPublishViewModel

/**
 * 分享到市场页面路由入口。
 *
 * @param navKey 导航参数，携带方案类型
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun MarketPublishRoute(
    navKey: MarketRoutes.MarketPublish,
    viewModel: MarketPublishViewModel = hiltViewModel<
        MarketPublishViewModel,
        MarketPublishViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 分享来源是否仍然有效。
    val uiState by viewModel.uiState.collectAsState()
    // 用户编辑的发布草稿。
    val draft by viewModel.draft.collectAsState()
    // 分类字典可能晚于草稿到达。
    val categories by viewModel.categories.collectAsState()
    // 名称与简介校验结果。
    val errors by viewModel.errors.collectAsState()
    // 发布请求期间锁定所有编辑操作。
    val saving by viewModel.saving.collectAsState()
    // 草稿是否偏离初始来源。
    val dirty by viewModel.isDirty.collectAsState()
    // 重置与放弃确认。
    val confirmation by viewModel.confirmation.collectAsState()
    MarketPublishScreen(
        uiState = uiState,
        formData = draft,
        categories = categories,
        errors = errors,
        saving = saving,
        dirty = dirty,
        confirmation = confirmation,
        onNameChange = viewModel::onNameChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onCategorySelected = viewModel::onCategorySelected,
        onSubmit = viewModel::save,
        onBack = viewModel::requestBack,
        onReset = viewModel::requestReset,
        onConfirmReset = viewModel::confirmReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onDismiss = viewModel::dismissConfirmation,
    )
}

/**
 * 市场发布页骨架。
 * @param uiState 来源状态
 * @param formData 发布草稿
 * @param categories 分类字典
 * @param errors 字段错误资源
 * @param saving 是否正在提交审核
 * @param dirty 是否有修改
 * @param confirmation 表单确认状态
 * @param onNameChange 修改方案名
 * @param onDescriptionChange 修改简介
 * @param onCategorySelected 选择分类
 * @param onSubmit 提交审核，返回首错字段
 * @param onBack 请求返回
 * @param onReset 请求恢复来源内容
 * @param onConfirmReset 确认恢复
 * @param onConfirmDiscard 确认放弃修改
 * @param onDismiss 关闭确认框
 */
@Composable
fun MarketPublishScreen(
    uiState: MarketPublishUiState = MarketPublishUiState.Success,
    formData: MarketPublishFormData = MarketPublishFormData(),
    categories: List<DictItem> = emptyList(),
    errors: Map<MarketPublishField, Int> = emptyMap(),
    saving: Boolean = false,
    dirty: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    onNameChange: (String) -> Unit = {},
    onDescriptionChange: (String) -> Unit = {},
    onCategorySelected: (Int) -> Unit = {},
    onSubmit: () -> MarketPublishField? = { null },
    onBack: () -> Unit = {},
    onReset: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    val title = stringResource(MarketRes.string.market_publish_title)
    val subtitle = stringResource(
        if (formData.mode == MarketMode.RULE) MarketRes.string.market_mode_rule else MarketRes.string.market_mode_record,
    )
    if (uiState == MarketPublishUiState.Missing) {
        AppScaffold(
            titleText = title,
            subtitle = subtitle,
            onBackClick = onBack,
            contentShouldConsumePadding = true,
        ) {
            EmptyData(message = CoreRes.string.market_share_source_missing, subtitle = null)
        }
        return
    }
    val rows = AppFormItems<MarketPublishField>().apply {
        marketPublishContent(
            formData, categories, errors, !saving, onNameChange, onDescriptionChange, onCategorySelected,
        )
    }
    AppFormScaffold(
        title = title,
        subtitle = stringResource(
            MarketRes.string.api_market_publish_subtitle,
            subtitle,
            stringResource(MarketRes.string.market_publish_submit),
        ),
        saving = saving,
        dirty = dirty,
        confirmation = confirmation,
        onBackRequest = onBack,
        onSave = { onSubmit()?.let(rows::indexOf) },
        onResetRequest = onReset,
        onConfirmReset = onConfirmReset,
        onConfirmDiscard = onConfirmDiscard,
        onDismissConfirmation = onDismiss,
    ) { rows.render(this) }
}

/**
 * 发布字段与只读规模摘要。
 * @param formData 草稿
 * @param categories 分类字典
 * @param errors 字段错误资源
 * @param editable 是否可编辑
 * @param onNameChange 修改名称
 * @param onDescriptionChange 修改简介
 * @param onCategorySelected 选择分类
 */
private fun AppFormItems<MarketPublishField>.marketPublishContent(
    formData: MarketPublishFormData,
    categories: List<DictItem>,
    errors: Map<MarketPublishField, Int>,
    editable: Boolean,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCategorySelected: (Int) -> Unit,
) {
    row("market-publish-name", MarketPublishField.Name) {
        AppInputView(
            value = formData.name,
            onValueChange = onNameChange,
            title = stringResource(MarketRes.string.market_publish_name),
            required = true,
            enabled = editable,
            errorMessage = errors[MarketPublishField.Name]?.let { stringResource(it) }.orEmpty(),
        )
    }
    row("market-publish-description", MarketPublishField.Description) {
        AppInputView(
            value = formData.description,
            onValueChange = onDescriptionChange,
            title = stringResource(MarketRes.string.market_publish_description),
            enabled = editable,
            label = stringResource(MarketRes.string.api_market_publish_description_hint),
            required = true,
            errorMessage = errors[MarketPublishField.Description]?.let { stringResource(it) }.orEmpty(),
            singleLine = false,
        )
    }
    row("market-publish-category") {
        AppFormGroup {
            item {
                AppDropdownPreference(
                    title = stringResource(MarketRes.string.market_publish_category),
                    items = listOf(stringResource(MarketRes.string.market_publish_category_none)) +
                        categories.map { it.name },
                    selectedIndex = categories.indexOfFirst { it.name == formData.category } + 1,
                    enabled = editable && categories.isNotEmpty(),
                    onSelectedIndexChange = onCategorySelected,
                )
            }
        }
    }
    row("market-publish-summary", visible = formData.summary.isNotBlank()) {
        AppFormGroup {
            item {
                AppBasicComponent(
                    title = stringResource(MarketRes.string.market_publish_summary),
                    summary = formData.summary,
                )
            }
        }
    }
}

/**
 * 分享到市场页面浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDevice
@Composable
private fun MarketPublishPreview() {
    AppTheme {
        MarketPublishScreen(
            categories = MARKET_CATEGORY_PREVIEW,
            formData = MarketPublishFormData(
                name = "妙手官方规则",
                description = "覆盖常用应用的开屏广告跳过规则。",
                category = "自动跳过",
                summary = "3 global · 13 apps · 40 rules",
            ),
        )
    }
}

/**
 * 分享到市场页面深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewMultiDeviceDark
@Composable
private fun MarketPublishPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketPublishScreen(
            categories = MARKET_CATEGORY_PREVIEW,
            formData = MarketPublishFormData(
                mode = MarketMode.RECORD,
                name = "每日签到",
                description = "打开应用后自动完成签到流程。",
                category = "签到任务",
                summary = "8 steps · 6s",
            ),
        )
    }
}

/**
 * 预览用的市场分类字典。
 *
 * 与线上字典同构，只覆盖分组展示所需的少量选项。
 *
 * @author Joker.X
 */
private val MARKET_CATEGORY_PREVIEW = listOf(
    DictItem(id = 33, name = "自动跳过"),
    DictItem(id = 34, name = "自动点击"),
    DictItem(id = 35, name = "免广告"),
    DictItem(id = 36, name = "签到任务"),
    DictItem(id = 37, name = "效率工具"),
    DictItem(id = 38, name = "其他"),
)
