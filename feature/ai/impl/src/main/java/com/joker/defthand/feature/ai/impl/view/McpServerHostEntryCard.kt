package com.joker.defthand.feature.ai.impl.view

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * 本地 MCP 服务设置入口卡片。
 *
 * 在摘要中展示服务当前是否正在监听，点击进入本地服务设置页；作为对外服务器列表的同级入口展示在 MCP 页顶部。
 * 是否运行由调用方从状态源收集后传入，使页面预览保持使用静态数据。
 *
 * @param running 本地 MCP 服务是否正在监听
 * @author Joker.X
 */
@Composable
internal fun McpServerHostEntryCard(running: Boolean) {
    val stateLabel = stringResource(
        if (running) AiImplRes.string.mcp_host_status_running else AiImplRes.string.mcp_host_status_stopped,
    )
    AppCard {
        AppListGroup {
            item(key = "local-server") {
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.mcp_host_title),
                    summary = stringResource(AiImplRes.string.mcp_host_entry_summary) + " · " + stateLabel,
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_server) },
                    containerTransform = true,
                    onClick = { AiNavigator.toMcpServerHost() },
                )
            }
        }
    }
}
