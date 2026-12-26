package com.joker.defthand.feature.market.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.base.state.BaseNetWorkUiState
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.navigation.MarketRoutes
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.network.BaseNetWorkView
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.scaffold.bottomSafeArea
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.market.impl.component.MarketReportSheet
import com.joker.defthand.feature.market.impl.component.MarketTimeText
import com.joker.defthand.feature.market.api.preview.MarketPreviewData
import com.joker.defthand.feature.market.impl.viewmodel.MarketDetailViewModel
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 方案详情页面路由入口。
 *
 * @param navKey 导航参数，携带方案类型与方案 ID
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
fun MarketDetailRoute(
    navKey: MarketRoutes.MarketDetail,
    viewModel: MarketDetailViewModel = hiltViewModel<
        MarketDetailViewModel,
        MarketDetailViewModel.Factory,
        >(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 详情加载状态：加载中、失败或方案数据。
    val uiState by viewModel.uiState.collectAsState()
    // 正文导入进行中，用于禁用底部按钮。
    val importing by viewModel.importing.collectAsState()

    MarketDetailScreen(
        uiState = uiState,
        mode = viewModel.mode,
        importing = importing,
        onBack = { navigateBack() },
        onRetry = viewModel::executeRequest,
        onImport = viewModel::onImport,
        onToggleFavorite = viewModel::onToggleFavorite,
        onReport = viewModel::onReport,
    )
}

/**
 * 方案详情页面骨架。
 *
 * 顶部栏是固定页面标题与作者信息；内容依次为基本信息卡（名称、版本、下载与说明）、
 * 方案信息与数据，举报入口在顶部栏，底部提供下载并安装。
 *
 * @param uiState 详情加载状态
 * @param mode 方案类型
 * @param importing 是否正在导入正文
 * @param onBack 返回回调
 * @param onRetry 重试回调
 * @param onImport 下载并安装回调
 * @param onToggleFavorite 收藏切换回调
 * @param onReport 举报回调，参数为举报原因与补充说明
 * @author Joker.X
 */
@Composable
fun MarketDetailScreen(
    uiState: BaseNetWorkUiState<MarketPlan> = BaseNetWorkUiState.Loading,
    mode: MarketMode = MarketMode.RULE,
    importing: Boolean = false,
    onBack: () -> Unit = {},
    onRetry: () -> Unit = {},
    onImport: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onReport: (Int, String?) -> Unit = { _, _ -> },
) {
    val plan = (uiState as? BaseNetWorkUiState.Success)?.data
    AppScaffold(
        titleText = stringResource(MarketRes.string.market_detail_title),
        // 作者与更新时间属于页面头部信息，交给骨架的副标题渲染。
        subtitle = plan?.let { metaText(it) }.orEmpty(),
        onBackClick = onBack,
        // 举报收进顶部栏，与列表页的入口位置保持一致。
        topBarActions = {
            AppIconButton(
                onClick = { MarketReportSheet.show(onSubmit = { reason, content -> onReport(reason, content) }) },
            ) {
                CommonIcon(
                    painter = painterResource(MarketRes.drawable.ic_tabler_message_report),
                    contentDescription = stringResource(MarketRes.string.market_action_report),
                )
            }
        },
        // 下载并安装是详情页的主操作，常驻吸底。
        bottomBar = {
            if (plan != null) {
                AppColumn(
                    modifier = Modifier.padding(bottom = bottomSafeArea()),
                    padding = SpaceHorizontalMedium,
                ) {
                    AppButton(text = stringResource(MarketRes.string.market_download),
                        onClick = onImport,
                        enabled = !importing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = SpaceVerticalSmall)
                    )
                }
            }
        },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        BaseNetWorkView(
            uiState = uiState,
            onRetry = onRetry,
        ) { detail ->
            MarketDetailContent(
                contentPadding = paddingValues,
                plan = detail,
                mode = mode,
                onToggleFavorite = onToggleFavorite,
            )
        }
    }
}

/**
 * 方案详情内容。
 *
 * 顶部是一张基本信息卡（分类、版本、下载数与方案说明），下面依次是方案信息与数据两个区块，
 * 区块标题使用项目封装的 [SectionHeading]。
 *
 * @param contentPadding 页面 Scaffold 内容边距
 * @param plan 方案数据
 * @param mode 方案类型
 * @param onToggleFavorite 收藏切换回调
 * @author Joker.X
 */
@Composable
private fun MarketDetailContent(
    contentPadding: PaddingValues,
    plan: MarketPlan,
    mode: MarketMode,
    onToggleFavorite: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        animatedPageItem(key = "market-detail-summary") {
            MarketDetailSummaryCard(plan = plan, onToggleFavorite = onToggleFavorite)
        }
        animatedPageItem(key = "market-detail-info") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(MarketRes.string.market_detail_section_info))
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                    AppListGroup {
                        item(key = "market-detail-info-type") {
                            MarketDetailRow(
                                label = stringResource(MarketRes.string.market_detail_field_type),
                                value = stringResource(
                                    if (mode == MarketMode.RECORD) {
                                        MarketRes.string.market_mode_record
                                    } else {
                                        MarketRes.string.market_mode_rule
                                    },
                                ),
                            )
                        }
                        plan.category?.takeIf { it.isNotBlank() }?.let { category ->
                            item(key = "market-detail-info-category") {
                                MarketDetailRow(
                                    label = stringResource(MarketRes.string.market_detail_field_category),
                                    value = category,
                                )
                            }
                        }
                        item(key = "market-detail-info-version") {
                            MarketDetailRow(
                                label = stringResource(MarketRes.string.market_detail_field_version),
                                value = stringResource(MarketRes.string.market_version, plan.version),
                            )
                        }
                        if (mode == MarketMode.RECORD) {
                            item(key = "market-detail-info-steps") {
                                MarketDetailRow(
                                    label = stringResource(MarketRes.string.market_detail_field_steps),
                                    value = stringResource(MarketRes.string.market_detail_steps_value, plan.stepCount),
                                )
                            }
                            item(key = "market-detail-info-duration") {
                                MarketDetailRow(
                                    label = stringResource(MarketRes.string.market_detail_field_duration),
                                    value = stringResource(MarketRes.string.market_detail_duration_value, plan.durationSeconds),
                                )
                            }
                        } else {
                            plan.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                                item(key = "market-detail-info-scale") {
                                    MarketDetailRow(
                                        label = stringResource(MarketRes.string.market_detail_field_scale),
                                        value = summary,
                                    )
                                }
                            }
                        }
                        item(key = "market-detail-info-format") {
                            MarketDetailRow(
                                label = stringResource(MarketRes.string.market_detail_field_format),
                                value = stringResource(
                                    if (mode == MarketMode.RECORD) {
                                        MarketRes.string.market_detail_format_json
                                    } else {
                                        MarketRes.string.market_detail_format_json5
                                    },
                                ),
                            )
                        }
                    }
                }
            }
        }
        animatedPageItem(key = "market-detail-data") {
            AppColumn(modifier = Modifier.padding(bottom = SpaceVerticalXSmall)) {
                AppPreferenceCategory(title = stringResource(MarketRes.string.market_detail_section_data))
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                    AppListGroup {
                        item(key = "market-detail-data-download") {
                            MarketDetailRow(
                                label = stringResource(MarketRes.string.market_detail_field_download),
                                value = plan.downloadCount.toString(),
                            )
                        }
                        item(key = "market-detail-data-favorite") {
                            MarketDetailRow(
                                label = stringResource(MarketRes.string.market_detail_field_favorite),
                                value = plan.favoriteCount.toString(),
                            )
                        }
                        item(key = "market-detail-data-report") {
                            MarketDetailRow(
                                label = stringResource(MarketRes.string.market_detail_field_report),
                                value = plan.reportCount.toString(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 方案基本信息卡。
 *
 * 第一行是方案名称与「版本 · 下载数」，右侧是可切换的收藏心形；方案说明与它们同属基本信息，
 * 因此放在分隔线下方的同一张卡片里。
 *
 * @param plan 方案数据
 * @param onToggleFavorite 收藏切换回调
 * @author Joker.X
 */
@Composable
private fun MarketDetailSummaryCard(
    plan: MarketPlan,
    onToggleFavorite: () -> Unit,
) {
    val description = plan.description?.takeIf { it.isNotBlank() }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppRow(
            padding = SpacePaddingLarge,
            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
                fillMaxWidth = false,
            ) {
                AppText(
                    text = plan.name,
                    level = AppTextLevel.SUBTITLE,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                AppText(
                    text = stringResource(
                        MarketRes.string.market_detail_version_downloads,
                        plan.version,
                        plan.downloadCount,
                    ),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceContainerVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppIconButton(onClick = onToggleFavorite, material = false) {
                CommonIcon(
                    painter = if (plan.favorited) painterResource(MarketRes.drawable.ic_tabler_heart_filled) else painterResource(CoreRes.drawable.ic_tabler_heart),
                    contentDescription = stringResource(
                        if (plan.favorited) MarketRes.string.market_fav_remove else MarketRes.string.market_action_favorite,
                    ),
                    tint = if (plan.favorited) AppColors.error else AppColors.onSurfaceContainerVariant,
                )
            }
        }
        if (description != null) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = SpacePaddingLarge),
                thickness = SpaceDivider,
                color = AppColors.dividerLine,
            )
            AppText(
                text = description,
                level = AppTextLevel.SECONDARY,
                color = AppColors.onSurfaceContainerVariant,
                modifier = Modifier.padding(
                    start = SpacePaddingLarge,
                    top = SpaceVerticalMedium,
                    end = SpacePaddingLarge,
                    bottom = SpacePaddingLarge,
                ),
            )
        }
    }
}

/**
 * 详情信息行。
 *
 * 纯展示字段使用 [BasicComponent]，不带右侧箭头，避免暗示可点击。
 *
 * @param label 字段名称
 * @param value 字段取值
 * @author Joker.X
 */
@Composable
private fun MarketDetailRow(label: String, value: String) {
    AppBasicComponent(
        title = label,
        endActions = {
            AppText(
                text = value,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceSecondary,
            )
        },
    )
}

/**
 * 作者与更新时间文案。
 *
 * @param plan 方案数据
 * @return 顶部栏副标题
 * @author Joker.X
 */
@Composable
private fun metaText(plan: MarketPlan): String {
    val author = plan.authorName?.takeIf { it.isNotBlank() } ?: "-"
    val time = MarketTimeText.relative(plan.updateTime ?: plan.createTime).orEmpty()
    return stringResource(MarketRes.string.market_detail_meta, author, time)
}

/**
 * 方案详情浅色预览。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun MarketDetailPreview() {
    AppTheme {
        MarketDetailScreen(
            uiState = BaseNetWorkUiState.Success(MarketPreviewData.plans[1]),
            mode = MarketMode.RECORD,
        )
    }
}

/**
 * 方案详情深色预览。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun MarketDetailPreviewDark() {
    AppTheme(darkTheme = true) {
        MarketDetailScreen(
            uiState = BaseNetWorkUiState.Success(MarketPreviewData.plans[0]),
            mode = MarketMode.RULE,
        )
    }
}
