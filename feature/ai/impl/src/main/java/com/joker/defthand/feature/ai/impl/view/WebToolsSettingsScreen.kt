package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.state.AiWebToolSettingsNotice
import com.joker.defthand.feature.ai.impl.state.AiWebToolSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiWebToolSettingsViewModel
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 网页工具设置页路由入口。
 *
 * 浏览器入口按当前对话标识打开该对话的浏览器会话，没有活动对话时才回落到手动浏览会话，
 * 用户因此能看到 Agent 在同一对话内打开的页面。
 *
 * @param viewModel 页面 ViewModel
 * @author Joker.X
 */
@Composable
internal fun WebToolsSettingsRoute(
    viewModel: AiWebToolSettingsViewModel = hiltViewModel(),
) {
    // 网页工具设置页面阶段：读取中、就绪或读取失败。
    val uiState by viewModel.uiState.collectAsState()
    // 编辑中的网页工具设置，保存前的所有改动都只停留在该状态。
    val settings by viewModel.settings.collectAsState()
    // 是否存在未保存的修改。
    val dirty by viewModel.dirty.collectAsState()
    // 是否正在保存。
    val saving by viewModel.saving.collectAsState()
    // 最近一次保存结果提示。
    val notice by viewModel.notice.collectAsState()

    WebToolsSettingsScreen(
        uiState = uiState,
        settings = settings,
        dirty = dirty,
        saving = saving,
        notice = notice,
        onRetry = viewModel::onRetry,
        onFetchTimeoutChange = viewModel::onFetchTimeoutChange,
        onFetchMaxCharsChange = viewModel::onFetchMaxCharsChange,
        onOpenBrowserPageChange = viewModel::onOpenBrowserPageChange,
        onOpenBrowser = {
            // 点击时读取当前对话标识：对话切换后入口仍指向当前对话的共享页面。
            val conversationId = AiConversationState.currentConversationId.value
            AiNavigator.toBrowser(AiBrowserSessionKeys.ofConversation(conversationId))
        },
        onSave = viewModel::onSave,
    )
}

/**
 * 网页工具设置页骨架。
 *
 * @param uiState 页面阶段
 * @param settings 编辑中的网页工具设置
 * @param dirty 是否存在未保存修改
 * @param saving 是否正在保存
 * @param notice 最近一次保存结果提示
 * @param onRetry 读取失败后的重试回调
 * @param onFetchTimeoutChange 抓取超时变化回调
 * @param onFetchMaxCharsChange 正文上限变化回调
 * @param onOpenBrowserPageChange 浏览器页面拉起开关变化回调
 * @param onOpenBrowser 打开当前对话浏览器页面的回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
internal fun WebToolsSettingsScreen(
    uiState: AiWebToolSettingsUiState = AiWebToolSettingsUiState.Loading,
    settings: AiWebToolSettings = AiWebToolSettings.DEFAULT,
    dirty: Boolean = false,
    saving: Boolean = false,
    notice: AiWebToolSettingsNotice? = null,
    onRetry: () -> Unit = {},
    onFetchTimeoutChange: (Int) -> Unit = {},
    onFetchMaxCharsChange: (Int) -> Unit = {},
    onOpenBrowserPageChange: (Boolean) -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onSave: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(AiImplRes.string.ai_web_tools_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            AiWebToolSettingsUiState.Loading -> PageLoading()
            AiWebToolSettingsUiState.Error -> EmptyError(onRetryClick = onRetry)
            AiWebToolSettingsUiState.Success -> WebToolsSettingsContent(
                contentPadding = paddingValues,
                settings = settings,
                dirty = dirty,
                saving = saving,
                notice = notice,
                onFetchTimeoutChange = onFetchTimeoutChange,
                onFetchMaxCharsChange = onFetchMaxCharsChange,
                onOpenBrowserPageChange = onOpenBrowserPageChange,
                onOpenBrowser = onOpenBrowser,
                onSave = onSave,
            )
        }
    }
}

/**
 * 网页工具设置页内容。
 *
 * 抓取超时与正文上限收进默认折叠的高级分组，浏览器页面开关与入口独立分组；
 * 所有改动只在点按保存后写入存储。
 *
 * @param contentPadding 页面安全区边距
 * @param settings 编辑中的网页工具设置
 * @param dirty 是否存在未保存修改
 * @param saving 是否正在保存
 * @param notice 最近一次保存结果提示
 * @param onFetchTimeoutChange 抓取超时变化回调
 * @param onFetchMaxCharsChange 正文上限变化回调
 * @param onOpenBrowserPageChange 浏览器页面拉起开关变化回调
 * @param onOpenBrowser 打开当前对话浏览器页面的回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
private fun WebToolsSettingsContent(
    contentPadding: PaddingValues,
    settings: AiWebToolSettings,
    dirty: Boolean,
    saving: Boolean,
    notice: AiWebToolSettingsNotice?,
    onFetchTimeoutChange: (Int) -> Unit,
    onFetchMaxCharsChange: (Int) -> Unit,
    onOpenBrowserPageChange: (Boolean) -> Unit,
    onOpenBrowser: () -> Unit,
    onSave: () -> Unit,
) {
    MiuixPageLazyColumn(contentPadding = contentPadding) {
        item(key = "web-advanced-title") {
            SectionHeading(
                titleResId = AiImplRes.string.ai_web_tools_section_advanced,
                topSpacing = 0.dp,
            )
        }
        item(key = "web-advanced") {
            WebToolsAdvancedBlock(
                settings = settings,
                onFetchTimeoutChange = onFetchTimeoutChange,
                onFetchMaxCharsChange = onFetchMaxCharsChange,
            )
        }
        item(key = "web-browser-title") {
            SectionHeading(titleResId = AiImplRes.string.ai_web_tools_section_browser)
        }
        item(key = "web-browser") {
            AppCard {
                AppListGroup {
                    item {
                        // 自动拉起只在导航就绪时生效；默认关闭，开启后会在工具导航时打断当前界面。
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_web_tools_open_on_use),
                            startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_world) },
                            summary = stringResource(AiImplRes.string.ai_web_tools_open_on_use_summary),
                            checked = settings.openBrowserPageOnUse,
                            onCheckedChange = onOpenBrowserPageChange,
                        )
                    }
                    item {
                        // 入口进入当前对话的浏览器会话，与 Agent 在同一对话内打开的页面共用。
                        AppArrowPreference(
                            title = stringResource(AiImplRes.string.ai_web_tools_open_browser),
                            startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_external_link) },
                            summary = stringResource(AiImplRes.string.ai_web_tools_open_browser_summary),
                            onClick = onOpenBrowser,
                        )
                    }
                }
            }
        }
        item(key = "web-save") {
            WebToolsSaveBlock(
                dirty = dirty,
                saving = saving,
                notice = notice,
                onSave = onSave,
            )
        }
    }
}

/**
 * 网页工具设置页浅色预览（默认设置，存在未保存修改）。
 *
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun WebToolsSettingsScreenPreview() {
    AppTheme {
        WebToolsSettingsScreen(
            uiState = AiWebToolSettingsUiState.Success,
            settings = AiWebToolSettings(fetchMaxChars = 16_000),
            dirty = true,
        )
    }
}

/**
 * 网页工具设置页深色预览（保存失败提示）。
 *
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun WebToolsSettingsScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        WebToolsSettingsScreen(
            uiState = AiWebToolSettingsUiState.Success,
            settings = AiWebToolSettings(),
            notice = AiWebToolSettingsNotice(text = "保存失败：网络不可用", isError = true),
        )
    }
}
