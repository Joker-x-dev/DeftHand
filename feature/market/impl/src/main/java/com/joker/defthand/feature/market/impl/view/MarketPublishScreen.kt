package com.joker.defthand.feature.market.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDevice
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewMultiDeviceDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.model.entity.DictItem
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.empty.EmptyData
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.feature.market.impl.state.MarketPublishFormData
import com.joker.defthand.feature.market.impl.state.MarketPublishUiState
import com.joker.defthand.feature.market.impl.viewmodel.MarketPublishViewModel
import io.github.suqi8.coui.kmp.preference.OverlayDropdownPreference
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.market.api.R as MarketRes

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
    // 页面阶段状态、表单数据、提交中与草稿存在标记。
    val uiState by viewModel.uiState.collectAsState()
    val formData by viewModel.formData.collectAsState()
    val submitting by viewModel.submitting.collectAsState()
    val missing by viewModel.missing.collectAsState()

    MarketPublishScreen(
        uiState = uiState,
        formData = formData,
        submitting = submitting,
        missing = missing,
        onNameChange = viewModel::onNameChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onCategorySelected = viewModel::onCategorySelected,
        onSubmit = viewModel::submit,
        onBack = { navigateBack() },
    )
}

/**
 * 分享到市场页面骨架。
 *
 * @param uiState 页面阶段状态
 * @param formData 表单数据
 * @param submitting 是否正在提交
 * @param missing 是否缺少待发布的方案
 * @param onNameChange 方案名称变更回调
 * @param onDescriptionChange 方案简介变更回调
 * @param onCategorySelected 分类选择回调
 * @param onSubmit 提交审核回调
 * @param onBack 返回回调
 * @author Joker.X
 */
@Composable
fun MarketPublishScreen(
    uiState: MarketPublishUiState = MarketPublishUiState.Success,
    formData: MarketPublishFormData = MarketPublishFormData(),
    submitting: Boolean = false,
    missing: Boolean = false,
    onNameChange: (String) -> Unit = {},
    onDescriptionChange: (String) -> Unit = {},
    onCategorySelected: (Int) -> Unit = {},
    onSubmit: () -> Unit = {},
    onBack: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(MarketRes.string.market_publish_title),
        // 副标题说明提交的方案类型，页面内不再重复类型信息。
        subtitle = stringResource(
            if (formData.mode == MarketMode.RULE) {
                MarketRes.string.market_mode_rule
            } else {
                MarketRes.string.market_mode_record
            },
        ),
        onBackClick = onBack,
        // 提交入口常驻吸底，页面内容整体上滚时不随之移动。
        bottomBar = {
            if (!missing) {
                AppColumn(
                    modifier = Modifier.padding(bottom = bottomSafeArea()),
                    padding = SpaceHorizontalMedium,
                ) {
                    AppButton(text = stringResource(MarketRes.string.market_publish_submit),
                        onClick = onSubmit,
                        enabled = !submitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpaceVerticalSmall)
                    )
                }
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        if (missing) {
            EmptyData(
                message = CoreRes.string.market_share_source_missing,
                subtitle = null,
            )
        } else {
            MarketPublishContent(
                contentPadding = paddingValues,
                formData = formData,
                onNameChange = onNameChange,
                onDescriptionChange = onDescriptionChange,
                onCategorySelected = onCategorySelected,
            )
        }
    }
}

/**
 * 分享到市场页面内容。
 *
 * @param contentPadding 页面 Scaffold 内容边距
 * @param formData 表单数据
 * @param onNameChange 方案名称变更回调
 * @param onDescriptionChange 方案简介变更回调
 * @param onCategorySelected 分类选择回调
 * @author Joker.X
 */
@Composable
private fun MarketPublishContent(
    contentPadding: PaddingValues,
    formData: MarketPublishFormData,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCategorySelected: (Int) -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "market-publish-name") {
            // 方案名称：卡片式输入框自带卡片，标题在卡片内部，外层不叠加 AppCard。
            AppInputView(
                value = formData.name,
                onValueChange = onNameChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(MarketRes.string.market_publish_name),
            )
        }
        item(key = "market-publish-description") {
            // 方案简介使用多行卡片形态，行数上限沿用 COUI 多行输入的默认值。
            AppInputView(
                value = formData.description,
                onValueChange = onDescriptionChange,
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(MarketRes.string.market_publish_description),
                singleLine = false,
            )
        }
        item(key = "market-publish-category") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                OverlayDropdownPreference(
                    title = stringResource(MarketRes.string.market_publish_category),
                    // 下拉右侧已经展示选中值，摘要只在未选择时说明缺省含义，避免同一文本出现两次。
                    summary = if (formData.category == null) {
                        stringResource(MarketRes.string.market_publish_category_none)
                    } else {
                        null
                    },
                    items = formData.categories.map { it.name },
                    selectedIndex = formData.categories.indexOfFirst { it.name == formData.category },
                    onSelectedIndexChange = onCategorySelected,
                )
            }
        }
        if (formData.summary.isNotBlank()) {
            item(key = "market-publish-summary") {
                // 规模摘要由本地方案统计得出，只做展示，不作为可编辑字段。
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    AppColumn(padding = SpacePaddingLarge) {
                        AppText(
                            text = stringResource(MarketRes.string.market_publish_summary),
                            level = AppTextLevel.LABEL,
                            color = AppColors.onSurfaceContainerVariant,
                        )
                        AppText(
                            text = formData.summary,
                            level = AppTextLevel.SECONDARY,
                        )
                    }
                }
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
            uiState = MarketPublishUiState.Success,
            formData = MarketPublishFormData(
                name = "妙手官方规则",
                description = "覆盖常用应用的开屏广告跳过规则。",
                category = "自动跳过",
                categories = MARKET_CATEGORY_PREVIEW,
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
            uiState = MarketPublishUiState.Success,
            formData = MarketPublishFormData(
                mode = MarketMode.RECORD,
                name = "每日签到",
                description = "打开应用后自动完成签到流程。",
                category = "签到任务",
                categories = MARKET_CATEGORY_PREVIEW,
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
