package com.joker.defthand.feature.market.api.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 方案分享弹层。
 *
 * 订阅列表与录制列表共用本弹层：只提供「分享到市场」与「导出文件」两个动作，
 * 标题由方案类型决定，不额外展示方案信息与取消按钮，关闭由手势与遮罩完成。
 *
 * @author Joker.X
 */
object MarketShareSheet {

    /**
     * 展示方案分享弹层。
     *
     * @param mode 方案类型，决定标题与导出格式
     * @param onShareToMarket 分享到市场回调
     * @param onExport 导出文件回调
     * @author Joker.X
     */
    fun show(
        mode: MarketMode,
        onShareToMarket: () -> Unit,
        onExport: () -> Unit,
        shareEnabled: Boolean = true,
        shareDisabledSummary: String? = null,
    ) {
        AppBottomSheetState.showContent(
            title = AppBottomSheetState.resolveString(
                if (mode == MarketMode.RULE) {
                    MarketRes.string.market_share_title_subs
                } else {
                    MarketRes.string.market_share_title_record
                },
            ),
            options = AppSheetOptions(
                // 内容自带左右边距，弹层不再叠加外框留白。
                outsideMargin = DpSize.Zero,
                insideMargin = DpSize.Zero,
            ),
            content = {
                MarketShareSheetContent(
                    mode = mode,
                    onShareToMarket = onShareToMarket,
                    onExport = onExport,
                    shareEnabled = shareEnabled,
                    shareDisabledSummary = shareDisabledSummary,
                )
            },
        )
    }
}

/**
 * 方案分享弹层内容。
 *
 * @param mode 方案类型
 * @param onShareToMarket 分享到市场回调，弹层关闭后触发
 * @param onExport 导出文件回调，弹层关闭后触发
 * @author Joker.X
 */
@Composable
private fun MarketShareSheetContent(
    mode: MarketMode,
    onShareToMarket: () -> Unit,
    onExport: () -> Unit,
    shareEnabled: Boolean = true,
    shareDisabledSummary: String? = null,
) {
    val settings = LocalAppSettings.current
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (settings.enableScrollEndHaptic) Modifier.scrollEndHaptic() else Modifier)
            .overScrollVertical(),
        contentPadding = PaddingValues(
            start = SpaceHorizontalMedium,
            end = SpaceHorizontalMedium,
            bottom = sheetBottomSpace() + SpaceVerticalMedium,
        ),
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
    ) {
        item {
            // 分享与导出是弹层内的设置行，分组卡片统一使用弹层次级容器底色。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                // 行间分隔线与首末行位置由 COUI 列表分组绘制。
                AppListGroup {
                    item(key = "share-to-market") {
                        AppArrowPreference(
                            title = stringResource(MarketRes.string.market_share_to_market),
                            // 非本人发布的方案只允许导出，禁用分享入口避免重复发布。
                            summary = shareDisabledSummary,
                            enabled = shareEnabled,
                            startAction = {
                                CommonIcon(
                                    painter = painterResource(CoreRes.drawable.ic_tabler_share),
                                    contentDescription = stringResource(MarketRes.string.market_share_to_market),
                                    tint = AppColors.primary,
                                )
                            },
                            onClick = {
                                if (shareEnabled) {
                                    // 先关闭弹层再跳转，避免返回时仍有弹层停留在页面上。
                                    AppBottomSheetState.hide()
                                    onShareToMarket()
                                }
                            },
                        )
                    }
                    item(key = "export-file") {
                        AppArrowPreference(
                            title = stringResource(
                                if (mode == MarketMode.RULE) {
                                    MarketRes.string.market_share_export_json5
                                } else {
                                    MarketRes.string.market_share_export_json
                                },
                            ),
                            startAction = {
                                CommonIcon(
                                    painter = painterResource(CoreRes.drawable.ic_tabler_download),
                                    contentDescription = stringResource(MarketRes.string.market_share_export_file),
                                    tint = AppColors.primary,
                                )
                            },
                            onClick = {
                                AppBottomSheetState.hide()
                                onExport()
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 方案分享弹层浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun MarketShareSheetPreview() {
    AppTheme {
        MarketShareSheetContent(
            mode = MarketMode.RULE,
            onShareToMarket = {},
            onExport = {},
        )
    }
}
