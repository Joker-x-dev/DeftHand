package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.ShapeXSmall
import com.joker.defthand.core.designsystem.theme.SizeIconBadge
import com.joker.defthand.core.designsystem.theme.SizeIconPage
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalLarge
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXSmall
import com.joker.defthand.core.designsystem.theme.SpaceVerticalXSmall
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.core.ui.component.preference.AppSwitchWithDividerPreference
import com.joker.defthand.core.ui.component.tag.AppTag
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.model.AiToolDisplay
import com.joker.defthand.feature.ai.impl.preview.AgentToolsPreviewData
import com.joker.defthand.feature.ai.impl.model.AiToolAuthTarget
import com.joker.defthand.feature.ai.impl.model.AiToolItem
import com.joker.defthand.feature.ai.impl.model.AiToolRequirementHint
import com.joker.defthand.feature.ai.impl.state.authTarget

/**
 * 单个工具设置行。
 *
 * 左侧点击打开完整说明，右侧开关独立控制启用状态，竖分隔线与两段各自的按压反馈由 COUI
 * 带分隔线设置项绘制。标题为工具名，摘要是工具说明的首句；行底只在需要时追加
 * 「未接入」警告与权限区：权限提示用次要色，紧随其后的「管理权限 >」用主色，两者同一行展示，
 * 与上方警告标签之间保留标准间距，完整说明在弹窗内滚动展示。
 *
 * @param tool 工具条目
 * @param onCheckedChange 开关变化回调
 * @param onInfoClick 打开说明回调
 * @param onManagePermissions 打开授权入口回调
 * @author Joker.X
 */
@Composable
internal fun AgentToolRow(
    tool: AiToolItem,
    onCheckedChange: (Boolean) -> Unit,
    onInfoClick: () -> Unit,
    onManagePermissions: (AiToolAuthTarget) -> Unit,
) {
    // 行底部只在存在警告或授权入口时组合，避免为无附加信息的工具预留高度。
    val bottomAction: (@Composable () -> Unit)? =
        if (!tool.implemented || tool.requirementHint != null || tool.authTarget != null) {
            {
                AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalXSmall)) {
                    if (!tool.implemented) {
                        // 执行层未接入是明确警告：即使开启也不会被模型真正调用。
                        AppRow(fillMaxWidth = false) {
                            AppTag(
                                text = stringResource(AiImplRes.string.ai_tools_not_implemented),
                                containerColor = AppColors.surfaceContainerHighest,
                                contentColor = AppColors.onSurfaceContainer,
                            )
                        }
                    }
                    if (tool.requirementHint != null || tool.authTarget != null) {
                        // 权限提示与 CTA 同一行：提示用次要色并可换行，CTA 保持主色与独立点击区。
                        AppRow(
                            horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tool.requirementHint?.let { hint ->
                                AppText(
                                    text = stringResource(requirementHintText(hint)),
                                    level = AppTextLevel.CAPTION,
                                    color = AppColors.onSurfaceVariantSummary,
                                    // 提示文字占用剩余宽度，空间不足时换行而不是截断。
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            if (tool.requirementHint != null && tool.authTarget != null) {
                                AppText(
                                    text = "·",
                                    level = AppTextLevel.CAPTION,
                                    color = AppColors.onSurfaceVariantSummary,
                                )
                            }
                            tool.authTarget?.let { target ->
                                AppRow(
                                    fillMaxWidth = false,
                                    modifier = Modifier
                                        .clip(ShapeXSmall)
                                        .clickable(role = Role.Button) { onManagePermissions(target) }
                                        .padding(vertical = SpaceVerticalXSmall),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalXSmall),
                                ) {
                                    AppText(
                                        text = stringResource(AiImplRes.string.ai_tools_manage_permissions),
                                        level = AppTextLevel.CAPTION,
                                        color = AppColors.primary,
                                    )
                                    CommonIcon(
                                        resId = CoreRes.drawable.ic_tabler_chevron_right,
                                        size = SizeIconBadge,
                                        tint = AppColors.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            null
        }

    AppSwitchWithDividerPreference(
        title = AiToolDisplay.name(tool.name),
        summary = toolSummary(tool.description),
        checked = tool.enabled,
        onCheckedChange = onCheckedChange,
        // 左侧点击打开完整说明，与右侧开关的启用语义分开。
        onClick = onInfoClick,
        startAction = {
            // 工具图标随开关状态着色，与右侧开关形成同一视觉反馈。
            CommonIcon(
                resId = AiToolDisplay.icon(tool.name),
                size = SizeIconPage,
                tint = if (tool.enabled) {
                    AppColors.primary
                } else {
                    AppColors.onSurfaceVariantSummary
                },
            )
        },
        bottomAction = bottomAction,
    )
}

/**
 * 工具说明首句摘要。
 *
 * 列表行只展示首句，最长 40 个字符，超出截断加省略号；完整说明由弹窗阅读，避免长段落撑高列表行。
 *
 * @param description 面向模型的工具说明
 * @return 列表行摘要
 * @author Joker.X
 */
private fun toolSummary(description: String): String {
    val firstSentence = description.substringBefore('。').ifBlank { description }
    return if (firstSentence.length <= 40) firstSentence else firstSentence.take(40).trimEnd() + "…"
}

/**
 * 工具设置行浅色与深色预览：未接入且缺少系统能力。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun AgentToolRowPreview() {
    val tool = AgentToolsPreviewData.tool(
        name = "press_key",
        description = "按下返回、主页、最近任务或粘贴等系统按键。",
        enabled = false,
        implemented = false,
        hint = AiToolRequirementHint.ACCESSIBILITY,
        authTarget = AiToolAuthTarget.PERMISSION_CENTER,
    )
    AppTheme {
        Box(
            modifier = Modifier
                .background(AppColors.background)
                .padding(SpaceHorizontalLarge),
        ) {
            AgentToolRow(
                tool = tool,
                onCheckedChange = {},
                onInfoClick = {},
                onManagePermissions = {},
            )
        }
    }
}
