package com.joker.defthand.feature.main.impl.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SizeIconEntry
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.main.api.R as MainRes
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 抽屉内的功能入口卡片。
 *
 * 模型管理、记忆、技能与浏览器直接进入对应页面；定时任务尚无页面，右侧展示「规划中」标签。
 * 五个入口统一取自本模块资源，图标尺寸与「规划中」标签样式保持一致。
 * 搜索期间由抽屉骨架整块收起，因此卡片自身不持有可见状态。
 *
 * 浏览器入口按当前对话取会话：同一对话内 Agent 已打开的网页，用户从侧边栏进入即可看到；
 * 没有活动对话时回落到手动会话，不与其他对话共享页面。
 *
 * @param conversationId 当前对话标识，为空表示没有活动对话
 * @author Joker.X
 */
@Composable
fun AiSidebarFeatureCard(conversationId: String? = null) {
    AppCard {
        // 五个入口同属一个分组，行间分隔线与行位置由 COUI 列表分组绘制。
        AppListGroup {
            item(key = MainRes.string.workspace_sidebar_models) {
                AiSidebarEntry(
                    iconRes = MainRes.drawable.ic_tabler_cpu_2,
                    label = MainRes.string.workspace_sidebar_models,
                    onClick = { AiNavigator.toModels() },
                )
            }
            item(key = MainRes.string.workspace_sidebar_memory) {
                AiSidebarEntry(
                    iconRes = MainRes.drawable.ic_tabler_brain,
                    label = MainRes.string.workspace_sidebar_memory,
                    onClick = { AiNavigator.toMemory() },
                )
            }
            item(key = MainRes.string.workspace_sidebar_skills) {
                AiSidebarEntry(
                    iconRes = MainRes.drawable.ic_tabler_puzzle,
                    label = MainRes.string.workspace_sidebar_skills,
                    onClick = { AiNavigator.toSkills() },
                )
            }
            item(key = MainRes.string.workspace_sidebar_browser) {
                AiSidebarEntry(
                    iconRes = MainRes.drawable.ic_tabler_browser,
                    label = MainRes.string.workspace_sidebar_browser,
                    // 会话键与 Agent 工具一致：同一对话读到同一页面，无对话时回到手动会话。
                    onClick = { AiNavigator.toBrowser(sidebarBrowserSessionKey(conversationId)) },
                )
            }
            // 定时任务没有对应页面，保持「规划中」并给出统一提示。
            item(key = MainRes.string.workspace_sidebar_schedule) {
                AiSidebarEntry(
                    iconRes = MainRes.drawable.ic_tabler_clock,
                    label = MainRes.string.workspace_sidebar_schedule,
                    planned = true,
                )
            }
        }
    }
}

/**
 * 解析侧边栏浏览器入口的会话键。
 *
 * 与 Agent 工具使用同一套键规则，保证「从侧边栏打开的浏览器」就是「当前对话里 Agent 打开的浏览器」；
 * 对话标识为空或空白时回落到手动浏览会话。
 *
 * @param conversationId 当前对话标识，可为空
 * @return 浏览器会话键
 * @author Joker.X
 */
internal fun sidebarBrowserSessionKey(conversationId: String?): String =
    AiBrowserSessionKeys.ofConversation(conversationId)

/**
 * 抽屉中的功能入口。
 *
 * 图标与文案同行排列，尚未开发的入口在右侧展示灰色「规划中」标签，点击统一给出同一条提示。
 *
 * @param iconRes 图标资源
 * @param label 入口文案资源
 * @param planned 是否为尚未开发的入口
 * @param onClick 点击回调；未开发入口忽略该回调
 * @author Joker.X
 */
@Composable
private fun AiSidebarEntry(
    @DrawableRes iconRes: Int,
    @StringRes label: Int,
    planned: Boolean = false,
    onClick: () -> Unit = {},
) {
    AppBasicComponent(
        title = stringResource(label),
        startAction = {
            CommonIcon(
                resId = iconRes,
                contentDescription = null,
                size = SizeIconEntry,
                tint = AppColors.onSurface,
            )
        },
        endActions = {
            if (planned) {
                AppText(
                    text = stringResource(MainRes.string.workspace_sidebar_planned),
                    level = AppTextLevel.LABEL,
                    color = AppColors.onSurfaceVariantSummary,
                )
            }
        },
        // 未开发入口统一给出规划提示，避免点击后没有任何反馈。
        onClick = if (planned) {
            { AppSnackbar.show(MainRes.string.workspace_sidebar_planned_hint) }
        } else {
            onClick
        },
    )
}
