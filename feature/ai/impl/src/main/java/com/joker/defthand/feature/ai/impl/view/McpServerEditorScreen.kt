package com.joker.defthand.feature.ai.impl.view

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.McpHeaderEditor
import com.joker.defthand.feature.ai.impl.component.McpOAuthAdvancedFields
import com.joker.defthand.feature.ai.impl.component.McpOAuthEditorFlowCard
import com.joker.defthand.feature.ai.impl.component.McpTestSection
import com.joker.defthand.feature.ai.impl.model.McpEditorError
import com.joker.defthand.feature.ai.impl.model.McpEditorErrorCode
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.state.McpServersUiState
import com.joker.defthand.feature.ai.impl.viewmodel.McpServerEditorViewModel

/**
 * MCP 服务器新增与编辑入口。
 * @param navKey 表单路由
 * @param viewModel 当前导航条目的编辑状态
 */
@Composable
internal fun McpServerEditorRoute(
    navKey: AiRoutes.McpServerEditor,
    viewModel: McpServerEditorViewModel = hiltViewModel<McpServerEditorViewModel, McpServerEditorViewModel.Factory>(
        creationCallback = { it.create(navKey) },
    ),
) {
    // 读取服务器配置的页面阶段。
    val uiState by viewModel.uiState.collectAsState()
    // 当前表单草稿。
    val draft by viewModel.editor.collectAsState()
    // 名称、地址或请求头的校验结果。
    val error by viewModel.editorError.collectAsState()
    // 连接测试进度与结果。
    val testState by viewModel.testState.collectAsState()
    // 浏览器授权进度。
    val oauthFlow by viewModel.oauthFlow.collectAsState()
    // OAuth 高级配置展开状态。
    val oauthAdvancedExpanded by viewModel.oauthAdvancedExpanded.collectAsState()
    // 保存期间禁用重复提交。
    val saving by viewModel.saving.collectAsState()
    // 仅持久化成功后返回来源页。
    val saved by viewModel.saved.collectAsState()
    LaunchedEffect(saved) {
        if (saved) navigateBack()
    }
    McpServerEditorScreen(
        uiState = uiState,
        isNew = navKey.serverId == null,
        draft = draft,
        error = error,
        testState = testState,
        oauthFlow = oauthFlow,
        oauthAdvancedExpanded = oauthAdvancedExpanded,
        saving = saving,
        onRetry = viewModel::load,
        actions = McpEditorActions(
            onNameChange = viewModel::onNameChange,
            onUrlChange = viewModel::onUrlChange,
            onProtocolModeChange = viewModel::onProtocolModeChange,
            onAuthorizationTypeChange = viewModel::onAuthorizationTypeChange,
            onTokenChange = viewModel::onTokenChange,
            onOAuthClientIdChange = viewModel::onOAuthClientIdChange,
            onOAuthClientSecretChange = viewModel::onOAuthClientSecretChange,
            onOAuthScopeChange = viewModel::onOAuthScopeChange,
            onOAuthAdvancedToggle = viewModel::onOAuthAdvancedToggle,
            onHeaderAdd = viewModel::onHeaderAdd,
            onHeaderRemove = viewModel::onHeaderRemove,
            onHeaderNameChange = viewModel::onHeaderNameChange,
            onHeaderValueChange = viewModel::onHeaderValueChange,
            onTest = viewModel::onTestConnection,
            onSave = viewModel::onSave,
            onOpenOAuthBrowser = viewModel::onOpenOAuthBrowser,
            onCancelOAuth = viewModel::cancelOAuthFlow,
        ),
    )
}

/**
 * 编辑页传递给表单的交互回调。
 * @param onNameChange 名称变化回调
 * @param onUrlChange 地址变化回调
 * @param onProtocolModeChange 协议模式变化回调
 * @param onAuthorizationTypeChange 认证方式变化回调
 * @param onTokenChange Token 变化回调
 * @param onOAuthClientIdChange OAuth Client ID 变化回调
 * @param onOAuthClientSecretChange OAuth Client Secret 变化回调
 * @param onOAuthScopeChange OAuth Scope 变化回调
 * @param onOAuthAdvancedToggle 切换 OAuth 高级选项展开状态
 * @param onHeaderAdd 添加请求头回调
 * @param onHeaderRemove 删除请求头回调
 * @param onHeaderNameChange 请求头名称变化回调
 * @param onHeaderValueChange 请求头取值变化回调
 * @param onTest 测试连接回调
 * @param onSave 保存回调
 * @param onOpenOAuthBrowser 重新打开 OAuth 浏览器
 * @param onCancelOAuth 取消 OAuth 授权
 */
private class McpEditorActions(
    val onNameChange: (String) -> Unit = {},
    val onUrlChange: (String) -> Unit = {},
    val onProtocolModeChange: (String) -> Unit = {},
    val onAuthorizationTypeChange: (String) -> Unit = {},
    val onTokenChange: (String) -> Unit = {},
    val onOAuthClientIdChange: (String) -> Unit = {},
    val onOAuthClientSecretChange: (String) -> Unit = {},
    val onOAuthScopeChange: (String) -> Unit = {},
    val onOAuthAdvancedToggle: () -> Unit = {},
    val onHeaderAdd: () -> Unit = {},
    val onHeaderRemove: (Int) -> Unit = {},
    val onHeaderNameChange: (Int, String) -> Unit = { _, _ -> },
    val onHeaderValueChange: (Int, String) -> Unit = { _, _ -> },
    val onTest: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onOpenOAuthBrowser: () -> Unit = {},
    val onCancelOAuth: () -> Unit = {},
)

/**
 * 服务器表单页面骨架。
 * @param uiState 配置加载阶段
 * @param isNew 是否新增服务器
 * @param draft 编辑草稿
 * @param error 字段错误
 * @param testState 测试结果
 * @param oauthFlow 授权进度
 * @param oauthAdvancedExpanded 高级选项展开状态
 * @param saving 是否保存中
 * @param onRetry 重新加载配置
 * @param actions 表单事件
 */
@Composable
private fun McpServerEditorScreen(
    uiState: McpServersUiState,
    isNew: Boolean,
    draft: McpServerEditorDraft?,
    error: McpEditorError? = null,
    testState: McpServerTestState = McpServerTestState.Idle,
    oauthFlow: McpOAuthFlowState = McpOAuthFlowState.Idle,
    oauthAdvancedExpanded: Boolean = false,
    saving: Boolean = false,
    onRetry: () -> Unit = {},
    actions: McpEditorActions = McpEditorActions(),
) {
    AppScaffold(
        titleText = stringResource(if (isNew) AiImplRes.string.ai_mcp_new_title else AiImplRes.string.ai_mcp_edit_title),
        onBackClick = { navigateBack() },
        contentShouldConsumePadding = true,
    ) { padding ->
        when {
            uiState == McpServersUiState.Error -> EmptyError(onRetryClick = onRetry)
            uiState == McpServersUiState.Loading || draft == null -> PageLoading()
            else -> McpServerEditorContent(
                contentPadding = padding,
                draft = draft,
                error = error,
                testState = testState,
                oauthFlow = oauthFlow,
                oauthAdvancedExpanded = oauthAdvancedExpanded,
                saving = saving,
                actions = actions,
            )
        }
    }
}

/**
 * 连接信息、认证配置、请求头与测试保存操作。
 * @param contentPadding 页面安全区
 * @param draft 编辑草稿
 * @param error 字段错误
 * @param testState 连接测试状态
 * @param oauthFlow 授权进度
 * @param oauthAdvancedExpanded 高级选项展开状态
 * @param saving 是否正在保存
 * @param actions 表单事件
 */
@Composable
private fun McpServerEditorContent(
    contentPadding: PaddingValues,
    draft: McpServerEditorDraft,
    error: McpEditorError?,
    testState: McpServerTestState,
    oauthFlow: McpOAuthFlowState,
    oauthAdvancedExpanded: Boolean,
    saving: Boolean,
    actions: McpEditorActions,
) {
    // 校验失败时自动展开请求头，便于定位错误行。
    var headersExpanded by rememberSaveable(draft.serverId) { mutableStateOf(draft.headers.isNotEmpty()) }
    val enabled = !saving && testState != McpServerTestState.Running
    val nameError = error?.takeIf { it.code == McpEditorErrorCode.NAME_REQUIRED }
        ?.let { mcpEditorErrorText(it) }
        .orEmpty()
    val urlError = error?.takeIf { it.code == McpEditorErrorCode.INVALID_URL }
        ?.let { mcpEditorErrorText(it) }
        .orEmpty()
    val headerError = error?.takeIf { it.headerIndex >= 0 }
    LaunchedEffect(headerError) {
        if (headerError != null) headersExpanded = true
    }
    MiuixPageLazyColumn(
        modifier = Modifier.imePadding(),
        contentPadding = contentPadding,
        bottomSafeArea = false,
    ) {
        item(key = "connection") {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_connection, topSpacing = 0.dp)
        }
        item(key = "mcp-editor-name") {
            AppInputView(
                value = draft.name,
                onValueChange = actions.onNameChange,
                title = stringResource(AiImplRes.string.ai_mcp_name),
                label = stringResource(AiImplRes.string.ai_mcp_name_hint),
                enabled = enabled,
                showClearButton = true,
                errorMessage = nameError,
            )
        }
        item(key = "mcp-editor-url") {
            AppInputView(
                value = draft.url,
                onValueChange = actions.onUrlChange,
                title = stringResource(AiImplRes.string.ai_mcp_url),
                label = stringResource(AiImplRes.string.ai_mcp_url_hint),
                enabled = enabled,
                showClearButton = true,
                errorMessage = urlError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        item(key = "mcp-editor-options") {
            // 下拉菜单保留长协议名称的完整文本。
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AppListGroup {
                    item(key = "mcp-editor-protocol") {
                        AppDropdownPreference(
                            items = listOf(
                                stringResource(AiImplRes.string.ai_mcp_protocol_auto),
                                stringResource(AiImplRes.string.ai_mcp_protocol_latest),
                                stringResource(AiImplRes.string.ai_mcp_protocol_legacy),
                            ),
                            selectedIndex = McpProtocolMode.values.indexOf(draft.protocolMode).coerceAtLeast(0),
                            title = stringResource(AiImplRes.string.ai_mcp_protocol_mode),
                            enabled = enabled,
                            onSelectedIndexChange = { index ->
                                McpProtocolMode.values.getOrNull(index)?.let(actions.onProtocolModeChange)
                            },
                        )
                    }
                    item(key = "mcp-editor-auth") {
                        AppDropdownPreference(
                            items = listOf(
                                stringResource(AiImplRes.string.ai_mcp_auth_none),
                                stringResource(AiImplRes.string.ai_mcp_auth_bearer),
                                stringResource(AiImplRes.string.ai_mcp_auth_oauth),
                            ),
                            selectedIndex = McpAuthorizationType.values.indexOf(draft.authorizationType).coerceAtLeast(0),
                            title = stringResource(AiImplRes.string.ai_mcp_auth_method),
                            enabled = enabled && oauthFlow !is McpOAuthFlowState.Discovering &&
                                oauthFlow !is McpOAuthFlowState.WaitingForBrowser,
                            onSelectedIndexChange = { index ->
                                McpAuthorizationType.values.getOrNull(index)?.let(actions.onAuthorizationTypeChange)
                            },
                        )
                    }
                }
            }
        }
        if (draft.authorizationType == McpAuthorizationType.BEARER) {
            item(key = "mcp-editor-token") {
                AppInputView(
                    value = draft.token,
                    errorMessage = error?.takeIf { it.code == McpEditorErrorCode.TOKEN_REQUIRED }
                        ?.let { mcpEditorErrorText(it) }.orEmpty(),
                    onValueChange = actions.onTokenChange,
                    title = stringResource(
                        if (draft.isNew) AiImplRes.string.ai_mcp_token else AiImplRes.string.ai_mcp_update_token,
                    ),
                    enabled = enabled,
                    showClearButton = true,
                    showPasswordToggle = true,
                    initialPasswordVisible = false,
                )
            }
        }
        if (draft.authorizationType == McpAuthorizationType.OAUTH) {
            item(key = "mcp-editor-oauth-hint") {
                AppText(
                    text = stringResource(AiImplRes.string.ai_mcp_oauth_add_hint),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
            if (oauthFlow !is McpOAuthFlowState.Idle) {
                item(key = "mcp-editor-oauth-flow") {
                    McpOAuthEditorFlowCard(
                        flow = oauthFlow,
                        enabled = true,
                        onOpenBrowser = actions.onOpenOAuthBrowser,
                        onCancel = actions.onCancelOAuth,
                    )
                }
            }
            item(key = "mcp-editor-oauth-advanced") {
                McpOAuthAdvancedFields(
                    expanded = oauthAdvancedExpanded,
                    onToggleExpanded = actions.onOAuthAdvancedToggle,
                    clientId = draft.oauthClientId,
                    onClientIdChange = actions.onOAuthClientIdChange,
                    clientSecret = draft.oauthClientSecret,
                    onClientSecretChange = actions.onOAuthClientSecretChange,
                    scope = draft.oauthScope,
                    onScopeChange = actions.onOAuthScopeChange,
                    enabled = enabled && oauthFlow !is McpOAuthFlowState.Discovering &&
                        oauthFlow !is McpOAuthFlowState.WaitingForBrowser,
                )
            }
        }
        item(key = "mcp-editor-headers") {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                McpHeaderEditor(
                    headers = draft.headers,
                    errorIndex = error?.headerIndex ?: -1,
                    expanded = headersExpanded,
                    enabled = enabled,
                    onExpandedChange = { expanded -> headersExpanded = expanded },
                    onAdd = actions.onHeaderAdd,
                    onRemove = actions.onHeaderRemove,
                    onNameChange = actions.onHeaderNameChange,
                    onValueChange = actions.onHeaderValueChange,
                )
                if (headerError != null) {
                    AppText(
                        text = mcpEditorErrorText(headerError),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.error,
                        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                    )
                }
            }
        }
        item(key = "mcp-editor-test") {
            McpTestSection(
                state = testState,
                enabled = enabled,
                onTest = actions.onTest,
            )
        }
        item(key = "mcp-editor-save") {
            AppButton(
                text = stringResource(AiImplRes.string.ai_mcp_save),
                onClick = actions.onSave,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                style = AppButtonStyle.FILLED,
            )
        }
    }
}

/**
 * 表单校验错误文案。
 *
 * 请求头错误附带从 1 开始的行号，便于与界面上的行顺序对应。
 *
 * @param error 校验错误
 * @return 可展示的错误说明
 * @author Joker.X
 */
@Composable
internal fun mcpEditorErrorText(error: McpEditorError): String {
    val index = error.headerIndex + 1
    return when (error.code) {
        McpEditorErrorCode.NAME_REQUIRED -> stringResource(AiImplRes.string.ai_mcp_error_name_required)
        McpEditorErrorCode.TOKEN_REQUIRED -> stringResource(AiImplRes.string.ai_mcp_notice_token_required)
        McpEditorErrorCode.INVALID_URL -> stringResource(AiImplRes.string.ai_mcp_error_url)
        McpEditorErrorCode.HEADER_NAME_FORBIDDEN ->
            stringResource(AiImplRes.string.ai_mcp_error_header_name, index)

        McpEditorErrorCode.HEADER_NAME_CHARSET ->
            stringResource(AiImplRes.string.ai_mcp_error_header_charset, index)

        McpEditorErrorCode.HEADER_NAME_DUPLICATED ->
            stringResource(AiImplRes.string.ai_mcp_error_header_duplicate, index)

        McpEditorErrorCode.HEADER_VALUE_INVALID ->
            stringResource(AiImplRes.string.ai_mcp_error_header_value, index)
    }
}

/** 新增服务器空表单。 */
@ScreenPreview
@Preview(name = "新增服务器", locale = "zh-rCN", widthDp = 360, heightDp = 800)
@Composable
private fun McpServerAddPreview() {
    AppTheme {
        McpServerEditorScreen(McpServersUiState.Success, isNew = true, draft = McpServerEditorDraft())
    }
}

/** 编辑服务器与连接测试成功状态。 */
@ScreenPreview
@Preview(name = "编辑服务器", locale = "zh-rCN", widthDp = 360, heightDp = 820)
@Composable
private fun McpServerEditorPreview() {
    AppTheme {
        McpServerEditorScreen(
            uiState = McpServersUiState.Success,
            isNew = false,
            draft = McpServerEditorDraft(
                serverId = "weather",
                name = "Weather API",
                url = "https://weather.example.com/mcp",
                authorizationType = McpAuthorizationType.BEARER,
            ),
            testState = McpServerTestState.Success("2025-03-26", "Weather", 6, false),
        )
    }
}

/** 窄屏深色 OAuth 表单。 */
@ScreenPreviewDark
@Preview(name = "OAuth", locale = "zh-rCN", widthDp = 320, heightDp = 820, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun McpServerEditorDarkPreview() {
    AppTheme(darkTheme = true) {
        McpServerEditorScreen(
            uiState = McpServersUiState.Success,
            isNew = false,
            draft = McpServerEditorDraft(
                serverId = "notes",
                name = "Notes",
                url = "https://notes.example.com/mcp",
                authorizationType = McpAuthorizationType.OAUTH,
            ),
        )
    }
}

/** 无效端点与必填字段错误提示。 */
@Preview(name = "地址校验", locale = "zh-rCN", widthDp = 320, heightDp = 720)
@Composable
private fun McpServerEditorValidationPreview() {
    AppTheme {
        McpServerEditorScreen(
            uiState = McpServersUiState.Success,
            isNew = true,
            draft = McpServerEditorDraft(name = "Notes", url = "notes"),
            error = McpEditorError(McpEditorErrorCode.INVALID_URL),
        )
    }
}

/** 浏览器授权等待期间可取消或重新打开授权链接。 */
@Preview(name = "等待授权", locale = "zh-rCN", widthDp = 360, heightDp = 920)
@Composable
private fun McpServerEditorWaitingPreview() {
    AppTheme {
        McpServerEditorScreen(
            uiState = McpServersUiState.Success,
            isNew = true,
            draft = McpServerEditorDraft(
                name = "Notes",
                url = "https://notes.example.com/mcp",
                authorizationType = McpAuthorizationType.OAUTH,
            ),
            saving = true,
            oauthFlow = McpOAuthFlowState.WaitingForBrowser("https://notes.example.com/authorize"),
        )
    }
}
