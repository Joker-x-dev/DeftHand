package com.joker.defthand.feature.ai.impl.view

import com.joker.defthand.core.ui.component.preference.AppPreferenceCategory
import com.joker.defthand.core.ui.component.list.animatedPageItem
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.form.AppFormGroup
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.preference.AppPreferenceIcon
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.feature.ai.api.datastore.AiWebToolSettings
import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.state.AiConversationState
import com.joker.defthand.feature.ai.impl.state.AiWebToolSettingsUiState
import com.joker.defthand.feature.ai.impl.viewmodel.AiWebToolSettingsViewModel
import com.joker.defthand.feature.ai.impl.R as AiImplRes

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
    val settings by viewModel.draft.collectAsState()
    // 是否存在未保存的修改。
    val dirty by viewModel.isDirty.collectAsState()
    // 是否正在保存。
    val saving by viewModel.saving.collectAsState()
    // 当前等待确认的重置或放弃操作。
    val confirmation by viewModel.confirmation.collectAsState()

    WebToolsSettingsScreen(
        uiState = uiState,
        settings = settings,
        dirty = dirty,
        saving = saving,
        confirmation = confirmation,
        onRetry = viewModel::onRetry,
        onFetchTimeoutChange = viewModel::onFetchTimeoutChange,
        onFetchMaxCharsChange = viewModel::onFetchMaxCharsChange,
        onOpenBrowserPageChange = viewModel::onOpenBrowserPageChange,
        onOpenBrowser = {
            // 点击时读取当前对话标识：对话切换后入口仍指向当前对话的共享页面。
            val conversationId = AiConversationState.currentConversationId.value
            AiNavigator.toBrowser(AiBrowserSessionKeys.ofConversation(conversationId))
        },
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onSave = {
            viewModel.save()
            null
        },
    )
}

/**
 * 网页工具设置页骨架。
 *
 * @param uiState 页面阶段
 * @param settings 编辑中的网页工具设置
 * @param dirty 是否存在未保存修改
 * @param saving 是否正在保存
 * @param confirmation 当前等待确认的重置或放弃操作
 * @param onRetry 读取失败后的重试回调
 * @param onFetchTimeoutChange 抓取超时变化回调
 * @param onFetchMaxCharsChange 正文上限变化回调
 * @param onOpenBrowserPageChange 浏览器页面拉起开关变化回调
 * @param onOpenBrowser 打开当前对话浏览器页面的回调
 * @param onBackRequest 返回请求
 * @param onResetRequest 重置请求
 * @param onConfirmDiscard 确认放弃修改
 * @param onConfirmReset 确认重置表单
 * @param onDismissConfirmation 关闭确认框
 * @param onSave 提交并返回首个错误条目下标
 * @author Joker.X
 */
@Composable
internal fun WebToolsSettingsScreen(
    uiState: AiWebToolSettingsUiState = AiWebToolSettingsUiState.Loading,
    settings: AiWebToolSettings = AiWebToolSettings.DEFAULT,
    dirty: Boolean = false,
    saving: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    onRetry: () -> Unit = {},
    onFetchTimeoutChange: (Int) -> Unit = {},
    onFetchMaxCharsChange: (Int) -> Unit = {},
    onOpenBrowserPageChange: (Boolean) -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onSave: () -> Int? = { null },
) {
    val title = stringResource(AiImplRes.string.ai_web_tools_title)
    when (uiState) {
        AiWebToolSettingsUiState.Loading -> AppScaffold(
            titleText = title,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) { PageLoading() }

        AiWebToolSettingsUiState.Error -> AppScaffold(
            titleText = title,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) {
            EmptyError(onRetryClick = onRetry)
        }

        AiWebToolSettingsUiState.Success -> AppFormScaffold(
            title = title,
            saving = saving,
            dirty = dirty,
            confirmation = confirmation,
            onBackRequest = onBackRequest,
            onSave = onSave,
            onResetRequest = onResetRequest,
            onConfirmDiscard = onConfirmDiscard,
            onConfirmReset = onConfirmReset,
            onDismissConfirmation = onDismissConfirmation,
        ) {
            webToolsSettingsContent(
                settings = settings,
                saving = saving,
                onFetchTimeoutChange = onFetchTimeoutChange,
                onFetchMaxCharsChange = onFetchMaxCharsChange,
                onOpenBrowserPageChange = onOpenBrowserPageChange,
                onOpenBrowser = onOpenBrowser,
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
 * @param settings 编辑中的网页工具设置
 * @param saving 是否正在保存
 * @param onFetchTimeoutChange 抓取超时变化回调
 * @param onFetchMaxCharsChange 正文上限变化回调
 * @param onOpenBrowserPageChange 浏览器页面拉起开关变化回调
 * @param onOpenBrowser 打开当前对话浏览器页面的回调
 * @author Joker.X
 */
private fun LazyListScope.webToolsSettingsContent(
    settings: AiWebToolSettings,
    saving: Boolean,
    onFetchTimeoutChange: (Int) -> Unit,
    onFetchMaxCharsChange: (Int) -> Unit,
    onOpenBrowserPageChange: (Boolean) -> Unit,
    onOpenBrowser: () -> Unit,
) {
    animatedPageItem(key = "web-advanced") {
        WebToolsAdvancedBlock(
            settings = settings,
            enabled = !saving,
            onFetchTimeoutChange = onFetchTimeoutChange,
            onFetchMaxCharsChange = onFetchMaxCharsChange,
        )
    }
    animatedPageItem(key = "web-browser") {
        AppPreferenceCategory(title = stringResource(AiImplRes.string.ai_web_tools_section_browser))
        AppFormGroup {
            item {
                // 自动拉起只在导航就绪时生效；默认关闭，开启后会在工具导航时打断当前界面。
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_web_tools_open_on_use),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_world) },
                    checked = settings.openBrowserPageOnUse,
                    enabled = !saving,
                    onCheckedChange = onOpenBrowserPageChange,
                )
            }
            item {
                // 入口进入当前对话的浏览器会话，与 Agent 在同一对话内打开的页面共用。
                AppArrowPreference(
                    title = stringResource(AiImplRes.string.ai_web_tools_open_browser),
                    startAction = { AppPreferenceIcon(AiImplRes.drawable.ic_tabler_external_link) },
                    enabled = !saving,
                    containerTransform = true,
                    onClick = onOpenBrowser,
                )
            }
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
 * 网页工具设置页深色预览（保存中禁用编辑）。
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
            saving = true,
        )
    }
}
