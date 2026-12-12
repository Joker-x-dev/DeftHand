package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.ShapeSmall
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpacePaddingSmall
import com.joker.defthand.core.designsystem.theme.SpacePaddingXSmall
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.preview.AgentToolsPreviewData
import com.joker.defthand.feature.ai.impl.model.AiToolAuthTarget
import com.joker.defthand.feature.system.api.navigation.SystemNavigator
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolGroup
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 工具分区标题：分区名称、已启用数量与整组开关。
 *
 * @param group 工具分组
 * @param onToggleGroup 整组开关回调，参数为目标启用状态
 * @author Joker.X
 */
@Composable
internal fun AgentToolsGroupHeader(
    group: AiToolGroup,
    onToggleGroup: (Boolean) -> Unit,
) {
    SectionHeading(
        titleText = stringResource(
            AiImplRes.string.ai_tools_group_title,
            stringResource(toolGroupTitle(group.category)),
            group.enabledCount,
            group.tools.size,
        ),
        // 整组开关：整组启用时提示可全部禁用，反之提示可全部启用。
        action = {
            AppText(
                text = stringResource(
                    if (group.allEnabled) {
                        AiImplRes.string.ai_tools_disable_all
                    } else {
                        AiImplRes.string.ai_tools_enable_all
                    },
                ),
                level = AppTextLevel.CAPTION,
                fontWeight = FontWeight.Medium,
                color = if (group.allEnabled) {
                    AppColors.onSurfaceVariantSummary
                } else {
                    AppColors.primary
                },
                maxLines = 1,
                modifier = Modifier
                    .clip(ShapeSmall)
                    .clickable(role = Role.Button) { onToggleGroup(!group.allEnabled) }
                    .padding(
                        horizontal = SpacePaddingSmall,
                        vertical = SpacePaddingXSmall,
                    ),
            )
        },
    )
}

/**
 * 工具分区卡片：卡片内逐项列出工具与单项开关。
 *
 * 同一分类下的工具属于一个列表分组，行位置与行间分隔线由 COUI 列表分组绘制。
 *
 * @param group 工具分组
 * @param onToolEnabledChange 单项开关回调，参数为工具名与是否启用
 * @param onToolInfoClick 打开工具说明回调
 * @author Joker.X
 */
@Composable
internal fun AgentToolsGroupCard(
    group: AiToolGroup,
    onToolEnabledChange: (String, Boolean) -> Unit,
    onToolInfoClick: (AiToolItem) -> Unit,
) {
    AppCard {
        AppListGroup {
            group.tools.forEach { tool ->
                item(key = tool.name) {
                    AgentToolRow(
                        tool = tool,
                        onCheckedChange = { enabled -> onToolEnabledChange(tool.name, enabled) },
                        onInfoClick = { onToolInfoClick(tool) },
                        onManagePermissions = { target ->
                            when (target) {
                                AiToolAuthTarget.PRIVILEGE_SERVICE -> SystemNavigator.toPrivilegeService()
                                AiToolAuthTarget.PERMISSION_CENTER -> SystemNavigator.toPermissionCenter()
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 工具分区浅色与深色预览：标题与卡片。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AgentToolsGroupSectionPreview() {
    val group = AgentToolsPreviewData.allGroups().first()
    AppTheme {
        Column(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AgentToolsGroupHeader(group = group, onToggleGroup = {})
            AgentToolsGroupCard(
                group = group,
                onToolEnabledChange = { _, _ -> },
                onToolInfoClick = {},
            )
        }
    }
}
