package com.joker.defthand.feature.rule.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.card.rememberContainerNavigation
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.rule.api.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.feature.rule.api.preview.RuleSubsListPreviewParameterProvider
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.component.SpaceHorizontalSmall
import com.joker.defthand.core.designsystem.component.SpaceVerticalXSmall
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalSmall as SpaceHorizontalSmallValue
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.feature.rule.api.model.RuleSubsViewEntry
import com.joker.defthand.core.ui.component.button.CardActionButton
import com.joker.defthand.core.ui.component.button.CardPillActionButton
import com.joker.defthand.core.ui.component.tag.AppTag
import io.github.suqi8.coui.kmp.basic.Switch
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.rule.api.R as RuleRes

/**
 * 订阅管理卡片。
 *
 * 用于订阅列表这类需要完整操作订阅的位置：标题行右侧是启用开关，标题下方依次是版本、作者与规则规模，
 * 底部一条操作行承载订阅级动作。卡片主体点击进入订阅详情，编辑入口固定在操作行左侧，
 * 右侧放更新与删除，符合「主操作靠右、次要操作靠左、破坏性操作在最右」的阅读顺序。
 *
 * 操作行按传入的回调动态生成：为空表示该动作在当前位置不需要，既不渲染按钮也不留空位。
 *
 * @param entry 订阅索引与正文
 * @param onToggleEnable 启用状态切换回调
 * @param onClick 卡片主体点击回调，订阅列表用于进入订阅详情
 * @param modifier 修饰符
 * @param updateAvailable 是否发现新版本，为 true 时在开关左侧展示更新标记
 * @param onEdit 进入编辑回调，为空时不展示入口
 * @param onShare 分享或上传回调，为空时不展示入口
 * @param onUpdate 检查并应用更新回调，为空时不展示入口
 * @param onDelete 删除回调，为空时不展示入口
 * @author Joker.X
 */
@Composable
fun RuleSubsManageItem(
    entry: RuleSubsViewEntry,
    onToggleEnable: (Long, Boolean) -> Unit,
    onClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    updateAvailable: Boolean = false,
    onEdit: ((Long) -> Unit)? = null,
    onShare: ((Long) -> Unit)? = null,
    onUpdate: ((Long) -> Unit)? = null,
    onDelete: ((Long) -> Unit)? = null,
) {
    val subscription = entry.subscription
    val subscriptionId = entry.subsItem.id
    val hasActions = onEdit != null || onShare != null || onUpdate != null || onDelete != null

    // 以整卡作为来源，尾部操作不参与正文转场。
    val navigation = rememberContainerNavigation(onClick = { onClick(subscriptionId) })
    AppCard(modifier = modifier.fillMaxWidth().then(navigation.modifier)) {
        // 标题行与操作行由 COUI 列表分组绘制分隔线，分隔线起点与标题内边距对齐。
        AppListGroup {
            item(key = "subs-info") {
                AppSwitchWithDividerPreference(
                    // 订阅正文读取失败时退回订阅标识，保证条目仍然可见。
                    title = subscription?.name ?: subscriptionId.toString(),
                    checked = entry.subsItem.enable,
                    onCheckedChange = { checked -> onToggleEnable(subscriptionId, checked) },
                    bottomAction = {
                        AppColumn {
                            if (subscription == null) {
                                AppText(
                                    text = stringResource(RuleRes.string.rule_subs_item_load_failed),
                                    level = AppTextLevel.LABEL,
                                    color = AppColors.onSurfaceContainerVariant,
                                )
                            } else {
                                AppText(
                                    text = stringResource(RuleRes.string.rule_subs_item_version, subscription.version),
                                    level = AppTextLevel.LABEL,
                                    color = AppColors.onSurfaceContainerVariant,
                                )
                                subscription.author?.takeIf { author -> author.isNotBlank() }?.let { author ->
                                    AppText(
                                        text = stringResource(RuleRes.string.rule_subs_item_author, author),
                                        level = AppTextLevel.LABEL,
                                        color = AppColors.onSurfaceContainerVariant,
                                    )
                                }
                                SpaceVerticalXSmall()
                                // 规则规模与启用状态共同决定该订阅是否参与匹配。
                                AppText(
                                    text = stringResource(
                                        RuleRes.string.rule_subs_item_summary,
                                        subscription.apps.size,
                                        subscription.groupsSize,
                                        if (entry.subsItem.enable) {
                                            stringResource(RuleRes.string.rule_subs_item_enabled)
                                        } else {
                                            stringResource(RuleRes.string.rule_subs_item_disabled)
                                        },
                                    ),
                                    level = AppTextLevel.SECONDARY,
                                    color = AppColors.onSurfaceContainerVariant,
                                )
                            }
                        }
                    },
                    onClick = navigation.onClick,
                    endActions = {
                        // 更新标记位于竖分隔线之前的行尾槽位，与开关分属不同操作。
                        if (updateAvailable) {
                            AppTag(
                                text = stringResource(RuleRes.string.rule_home_subs_update),
                                containerColor = AppColors.warningContainer,
                                contentColor = AppColors.onWarningContainer,
                            )
                        }
                    },
                )
            }
            if (hasActions) {
                item(key = "subs-actions") {
                    AppRow(
                        padding = SpacePaddingLarge,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AppRow(
                            fillMaxWidth = false,
                            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
                        ) {
                            onEdit?.let { action ->
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_pencil),
                                    contentDescription = stringResource(RuleRes.string.rule_action_edit),
                                    onClick = { action(subscriptionId) },
                                )
                            }
                            onShare?.let { action ->
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_share),
                                    contentDescription = stringResource(RuleRes.string.rule_subs_action_share),
                                    onClick = { action(subscriptionId) },
                                )
                            }
                        }
                        AppRow(
                            fillMaxWidth = false,
                            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalSmallValue),
                        ) {
                            onUpdate?.let { action ->
                                CardPillActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_cloud_upload),
                                    text = stringResource(RuleRes.string.rule_subs_action_update),
                                    onClick = { action(subscriptionId) },
                                )
                            }
                            onDelete?.let { action ->
                                CardActionButton(
                                    icon = painterResource(CoreRes.drawable.ic_tabler_trash),
                                    contentDescription = stringResource(RuleRes.string.rule_subs_action_delete),
                                    onClick = { action(subscriptionId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 订阅管理卡片浅色 + 深色预览
 *
 * @param entries 订阅样本，覆盖启用与停用两种摘要
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun RuleSubsManageItemPreview(
    @PreviewParameter(RuleSubsListPreviewParameterProvider::class) entries: List<RuleSubsViewEntry>,
) {
    AppTheme {
        entries.firstOrNull()?.let { entry ->
            RuleSubsManageItem(
                entry = entry,
                onToggleEnable = { _, _ -> },
                onClick = {},
                updateAvailable = true,
                onEdit = {},
                onShare = {},
                onUpdate = {},
                onDelete = {},
            )
        }
    }
}
