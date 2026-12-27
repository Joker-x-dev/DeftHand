package com.joker.defthand.feature.market.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.market.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceDivider
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.feature.market.api.model.MarketMode
import com.joker.defthand.feature.market.api.model.MarketPlan
import com.joker.defthand.feature.market.api.model.MarketStatus
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.feature.market.api.preview.MarketPreviewData
import io.github.suqi8.coui.kmp.basic.HorizontalDivider
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.market.api.R as MarketRes

/**
 * 市场方案卡片。
 *
 * 市场列表与我的发布共用同一张卡片：标题行是名称与收藏心形，下方依次是简介、
 * 分类与作者信息，底部分隔线之后是下载收藏统计与方案规模。
 * 我的发布额外展示审核状态，审核未通过时补充审核意见。
 *
 * @param plan 方案数据
 * @param mode 方案类型
 * @param modifier 修饰符
 * @param onClick 卡片点击回调
 * @param showStatus 是否展示审核状态，我的发布使用
 * @param onFavoriteClick 收藏点击回调，为空时心形仅展示当前收藏状态
 * @author Joker.X
 */
@Composable
fun MarketPlanCard(
    plan: MarketPlan,
    mode: MarketMode,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    showStatus: Boolean = false,
    onFavoriteClick: (() -> Unit)? = null,
) {
    // 收藏状态以服务端下发值为准，切换时由上层先更新数据再重组。
    val favorited = plan.favorited
    AppCard(
        modifier = modifier.fillMaxWidth(),
        containerTransform = true,
        onClick = onClick,
    ) {
        AppColumn(
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            padding = SpacePaddingLarge,
        ) {
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                // 方案类型由所在标签页表达，卡片不再重复类型标签。
                AppText(
                    text = plan.name,
                    style = AppTextStyles.title4,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (showStatus) {
                    MarketStatusTag(status = plan.statusEnum)
                }
                if (onFavoriteClick != null) {
                    // 可交互的心形使用图标按钮，保留点击反馈与无障碍操作语义。
                    AppIconButton(onClick = onFavoriteClick, material = false) {
                        CommonIcon(
                            painter = if (favorited) painterResource(MarketRes.drawable.ic_tabler_heart_filled) else painterResource(CoreRes.drawable.ic_tabler_heart),
                            contentDescription = stringResource(
                                if (favorited) MarketRes.string.market_fav_remove else MarketRes.string.market_action_favorite,
                            ),
                            tint = if (favorited) AppColors.error else AppColors.onSurfaceContainerVariant,
                        )
                    }
                } else {
                    CommonIcon(
                        painter = if (favorited) painterResource(MarketRes.drawable.ic_tabler_heart_filled) else painterResource(CoreRes.drawable.ic_tabler_heart),
                        contentDescription = stringResource(MarketRes.string.market_action_favorite),
                        tint = if (favorited) AppColors.error else AppColors.onSurfaceContainerVariant,
                    )
                }
            }
            plan.description?.takeIf { it.isNotBlank() }?.let { description ->
                AppText(
                    text = description,
                    level = AppTextLevel.SECONDARY,
                    color = AppColors.onSurfaceContainerVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppRow(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall)) {
                plan.category?.takeIf { it.isNotBlank() }?.let { category ->
                    AppTag(
                        text = category,
                        containerColor = AppColors.tertiaryContainer,
                        contentColor = AppColors.onTertiaryContainer,
                    )
                }
                AppText(
                    text = buildMetaText(plan),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceContainerVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = SpaceVerticalSmall),
                thickness = SpaceDivider,
                color = AppColors.dividerLine,
            )
            AppRow(horizontalArrangement = Arrangement.SpaceBetween) {
                AppRow(
                    fillMaxWidth = false,
                    horizontalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
                ) {
                    MarketStatItem(
                        icon = painterResource(CoreRes.drawable.ic_tabler_download),
                        count = plan.downloadCount,
                        description = stringResource(MarketRes.string.market_stat_download),
                    )
                    MarketStatItem(
                        icon = painterResource(CoreRes.drawable.ic_tabler_heart),
                        count = plan.favoriteCount,
                        description = stringResource(MarketRes.string.market_action_favorite),
                    )
                }
                // 规则方案展示作者填写的规模摘要，录制方案展示步骤数与总时长。
                val scaleText = if (mode == MarketMode.RECORD) {
                    stringResource(
                        MarketRes.string.market_scale_record,
                        plan.stepCount,
                        plan.durationSeconds,
                    )
                } else {
                    plan.summary.orEmpty()
                }
                if (scaleText.isNotBlank()) {
                    AppText(
                        text = scaleText,
                        level = AppTextLevel.LABEL,
                        color = AppColors.onSurfaceContainerVariant,
                    )
                }
            }
            // 跨模块属性无法智能转换，先取局部值
            val auditReason = plan.reason
            if (showStatus && auditReason?.isNotBlank() == true) {
                AppText(
                    text = stringResource(MarketRes.string.market_audit_reason, auditReason),
                    level = AppTextLevel.LABEL,
                    color = AppColors.error,
                )
            }
        }
    }
}

/**
 * 拼接作者、发布时间与版本号。
 *
 * 缺失的片段直接省略，避免出现连续的间隔符。
 *
 * @param plan 方案数据
 * @return 元信息文本
 * @author Joker.X
 */
@Composable
private fun buildMetaText(plan: MarketPlan): String {
    val time = MarketTimeText.relative(plan.updateTime ?: plan.createTime)
    return listOfNotNull(
        plan.authorName?.takeIf { it.isNotBlank() },
        time,
        stringResource(MarketRes.string.market_version, plan.version),
    ).joinToString(" · ")
}

/**
 * 方案审核状态标签。
 *
 * @param status 方案状态
 * @author Joker.X
 */
@Composable
private fun MarketStatusTag(status: MarketStatus) {
    val container = when (status) {
        MarketStatus.PENDING -> AppColors.warningContainer
        MarketStatus.ONLINE -> AppColors.successContainer
        MarketStatus.REJECTED -> AppColors.errorContainer
        MarketStatus.OFFLINE -> AppColors.secondaryContainer
    }
    val content = when (status) {
        MarketStatus.PENDING -> AppColors.onWarningContainer
        MarketStatus.ONLINE -> AppColors.onSuccessContainer
        MarketStatus.REJECTED -> AppColors.onErrorContainer
        MarketStatus.OFFLINE -> AppColors.onSecondaryContainer
    }
    AppTag(
        text = stringResource(status.labelResId()),
        containerColor = container,
        contentColor = content,
    )
}

/**
 * 统计项。
 *
 * @param icon 统计图标
 * @param count 统计数值
 * @param description 无障碍描述
 * @author Joker.X
 */
@Composable
private fun MarketStatItem(
    icon: Painter,
    count: Int,
    description: String,
) {
    AppRow(
        fillMaxWidth = false,
        horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CommonIcon(
            painter = icon,
            contentDescription = description,
            size = null,
            tint = AppColors.onSurfaceContainerVariant,
        )
        AppText(
            text = count.toString(),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceContainerVariant,
        )
    }
}

/**
 * 方案状态对应的文案资源。
 *
 * @return 状态文案资源 ID
 * @author Joker.X
 */
fun MarketStatus.labelResId(): Int = when (this) {
    MarketStatus.PENDING -> MarketRes.string.market_status_pending
    MarketStatus.ONLINE -> MarketRes.string.market_status_online
    MarketStatus.REJECTED -> MarketRes.string.market_status_rejected
    MarketStatus.OFFLINE -> MarketRes.string.market_status_offline
}

/**
 * 市场方案卡片浅色 + 深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun MarketPlanCardPreview() {
    AppTheme {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
            MarketPlanCard(plan = MarketPreviewData.plans[0], mode = MarketMode.RULE)
            MarketPlanCard(
                plan = MarketPreviewData.myPlans[0],
                mode = MarketMode.RECORD,
                showStatus = true,
            )
        }
    }
}
