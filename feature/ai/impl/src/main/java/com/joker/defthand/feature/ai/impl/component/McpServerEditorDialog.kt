package com.joker.defthand.feature.ai.impl.component

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.CommonIcon
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.state.AppBottomSheetState
import com.joker.defthand.core.state.AppSheetOptions
import com.joker.defthand.core.state.LocalAppSettings
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.mcp.McpAuthorizationType
import com.joker.defthand.feature.ai.api.model.mcp.McpProtocolMode
import com.joker.defthand.feature.ai.impl.model.McpEditorError
import com.joker.defthand.feature.ai.impl.model.McpEditorErrorCode
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.model.McpServerEditorDraft
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import io.github.suqi8.coui.kmp.utils.overScrollVertical
import io.github.suqi8.coui.kmp.utils.scrollEndHaptic
import com.joker.defthand.core.resource.R as CoreRes
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * MCP 服务器编辑弹层的表单快照。
 *
 * 弹层内容由全局宿主在 Scaffold 域渲染，与发起编辑的页面组合树分离；快照保存最近一次组合传入的
 * 草稿、校验状态、测试状态、OAuth 流程状态与回调，弹层内容每次组合读取快照，因此始终展示最新草稿。
 *
 * @author Joker.X
 */
private class McpEditorSheetState {
    /** 编辑草稿，null 表示弹层内容不再展示。 */
    var draft: McpServerEditorDraft? by mutableStateOf(null)

    /** 表单校验错误。 */
    var error: McpEditorError? by mutableStateOf(null)

    /** 连接测试状态。 */
    var testState: McpServerTestState by mutableStateOf(McpServerTestState.Idle)

    /** OAuth 授权流程状态。 */
    var oauthFlow: McpOAuthFlowState by mutableStateOf(McpOAuthFlowState.Idle)

    /** OAuth 高级选项区是否展开。 */
    var oauthAdvancedExpanded: Boolean by mutableStateOf(false)

    /** 是否正在保存。 */
    var saving: Boolean by mutableStateOf(false)

    /** 请求头编辑区是否展开，打开时按已有请求头决定。 */
    var headersExpanded: Boolean by mutableStateOf(false)

    /** 关闭回调。 */
    var onDismiss: () -> Unit = {}

    /** 名称变化回调。 */
    var onNameChange: (String) -> Unit = {}

    /** 地址变化回调。 */
    var onUrlChange: (String) -> Unit = {}

    /** 协议模式变化回调。 */
    var onProtocolModeChange: (String) -> Unit = {}

    /** 认证方式变化回调。 */
    var onAuthorizationTypeChange: (String) -> Unit = {}

    /** Token 变化回调。 */
    var onTokenChange: (String) -> Unit = {}

    /** OAuth Client ID 变化回调。 */
    var onOAuthClientIdChange: (String) -> Unit = {}

    /** OAuth Client Secret 变化回调。 */
    var onOAuthClientSecretChange: (String) -> Unit = {}

    /** OAuth Scope 变化回调。 */
    var onOAuthScopeChange: (String) -> Unit = {}

    /** 切换 OAuth 高级选项展开状态。 */
    var onOAuthAdvancedToggle: () -> Unit = {}

    /** 添加请求头回调。 */
    var onHeaderAdd: () -> Unit = {}

    /** 删除请求头回调。 */
    var onHeaderRemove: (Int) -> Unit = {}

    /** 请求头名称变化回调。 */
    var onHeaderNameChange: (Int, String) -> Unit = { _, _ -> }

    /** 请求头取值变化回调。 */
    var onHeaderValueChange: (Int, String) -> Unit = { _, _ -> }

    /** 测试连接回调。 */
    var onTest: () -> Unit = {}

    /** 保存回调。 */
    var onSave: () -> Unit = {}

    /** 删除回调。 */
    var onDelete: () -> Unit = {}

    /** 重新打开 OAuth 浏览器。 */
    var onOpenOAuthBrowser: () -> Unit = {}

    /** 取消 OAuth 授权。 */
    var onCancelOAuth: () -> Unit = {}
}

/**
 * MCP 服务器新增与编辑弹层。
 *
 * 表单字段顺序：名称、端点地址、协议模式（自动/现代无状态/兼容会话）、认证方式（无认证/Bearer/OAuth）、
 * 随认证方式出现的令牌或 OAuth 授权信息与高级选项、可选自定义请求头、校验错误、连接测试与删除入口。
 * 标题栏左侧关闭、右侧保存；保存 OAuth 服务器时先由 ViewModel 完成浏览器授权再发现并保存。
 *
 * @param draft 编辑草稿，null 表示弹层关闭
 * @param error 表单校验错误
 * @param testState 连接测试状态
 * @param oauthFlow OAuth 授权流程状态
 * @param oauthAdvancedExpanded OAuth 高级选项区是否展开
 * @param saving 是否正在保存
 * @param onDismiss 关闭回调
 * @param onNameChange 名称变化回调
 * @param onUrlChange 地址变化回调
 * @param onProtocolModeChange 协议模式变化回调
 * @param onAuthorizationTypeChange 认证方式变化回调
 * @param onTokenChange Token 变化回调
 * @param onOAuthClientIdChange OAuth Client ID 变化回调
 * @param onOAuthClientSecretChange OAuth Client Secret 变化回调
 * @param onOAuthScopeChange OAuth Scope 变化回调
 * @param onOAuthAdvancedToggle 切换 OAuth 高级选项展开状态
 * @param onOpenOAuthBrowser 重新打开浏览器
 * @param onCancelOAuth 取消 OAuth 授权
 * @param onHeaderAdd 添加请求头回调
 * @param onHeaderRemove 删除请求头回调
 * @param onHeaderNameChange 请求头名称变化回调
 * @param onHeaderValueChange 请求头取值变化回调
 * @param onTest 测试连接回调
 * @param onSave 保存回调
 * @param onDelete 删除回调，新增草稿不展示删除入口
 * @author Joker.X
 */
@Composable
internal fun McpServerEditorDialog(
    draft: McpServerEditorDraft?,
    error: McpEditorError?,
    testState: McpServerTestState,
    oauthFlow: McpOAuthFlowState = McpOAuthFlowState.Idle,
    oauthAdvancedExpanded: Boolean = false,
    saving: Boolean,
    onDismiss: () -> Unit,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onProtocolModeChange: (String) -> Unit = {},
    onAuthorizationTypeChange: (String) -> Unit = {},
    onTokenChange: (String) -> Unit,
    onOAuthClientIdChange: (String) -> Unit = {},
    onOAuthClientSecretChange: (String) -> Unit = {},
    onOAuthScopeChange: (String) -> Unit = {},
    onOAuthAdvancedToggle: () -> Unit = {},
    onOpenOAuthBrowser: () -> Unit = {},
    onCancelOAuth: () -> Unit = {},
    onHeaderAdd: () -> Unit,
    onHeaderRemove: (Int) -> Unit,
    onHeaderNameChange: (Int, String) -> Unit,
    onHeaderValueChange: (Int, String) -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
) {
    // 表单快照写入当前组合的草稿与回调，供全局弹层内容读取。
    val state = remember { McpEditorSheetState() }
    state.draft = draft
    state.error = error
    state.testState = testState
    state.oauthFlow = oauthFlow
    state.oauthAdvancedExpanded = oauthAdvancedExpanded
    state.saving = saving
    state.onDismiss = onDismiss
    state.onNameChange = onNameChange
    state.onUrlChange = onUrlChange
    state.onProtocolModeChange = onProtocolModeChange
    state.onAuthorizationTypeChange = onAuthorizationTypeChange
    state.onTokenChange = onTokenChange
    state.onOAuthClientIdChange = onOAuthClientIdChange
    state.onOAuthClientSecretChange = onOAuthClientSecretChange
    state.onOAuthScopeChange = onOAuthScopeChange
    state.onOAuthAdvancedToggle = onOAuthAdvancedToggle
    state.onOpenOAuthBrowser = onOpenOAuthBrowser
    state.onCancelOAuth = onCancelOAuth
    state.onHeaderAdd = onHeaderAdd
    state.onHeaderRemove = onHeaderRemove
    state.onHeaderNameChange = onHeaderNameChange
    state.onHeaderValueChange = onHeaderValueChange
    state.onTest = onTest
    state.onSave = onSave
    state.onDelete = onDelete

    val open = draft != null
    LaunchedEffect(open) {
        if (open) {
            // 打开时按已有的请求头决定编辑区初始展开状态。
            state.headersExpanded = state.draft?.headers?.isNotEmpty() == true
            // 标题在打开时解析：新增与编辑共用同一份弹层内容。
            AppBottomSheetState.showContent(
                title = AppBottomSheetState.resolveString(
                    if (state.draft?.isNew != false) {
                        AiImplRes.string.ai_mcp_new_title
                    } else {
                        AiImplRes.string.ai_mcp_edit_title
                    },
                ),
                options = AppSheetOptions(
                    // 标题栏左右与其它表单弹层一致：左侧关闭、右侧保存，均带页面同等边距。
                    startAction = {
                        AppIconButton(
                            onClick = state.onDismiss,
                            modifier = Modifier.padding(start = SpaceHorizontalMedium),
                            enabled = !state.saving,
                        ) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_x),
                                contentDescription = stringResource(AiImplRes.string.ai_mcp_cancel),
                            )
                        }
                    },
                    endAction = {
                        AppIconButton(
                            onClick = { if (!state.saving) state.onSave() },
                            modifier = Modifier.padding(end = SpaceHorizontalMedium),
                            enabled = !state.saving,
                        ) {
                            CommonIcon(
                                painter = painterResource(CoreRes.drawable.ic_tabler_check),
                                contentDescription = stringResource(AiImplRes.string.ai_mcp_save),
                            )
                        }
                    },
                    // 内容自带左右边距，弹层不再叠加外框留白。
                    outsideMargin = DpSize.Zero,
                    insideMargin = DpSize.Zero,
                ),
                onDismissRequest = { if (!state.saving) state.onDismiss() },
                content = { McpServerEditorSheetContent(state = state) },
            )
        } else {
            AppBottomSheetState.hide()
        }
    }
    // 页面离开组合时收起弹层，避免残留内容覆盖其它页面。
    DisposableEffect(Unit) {
        onDispose {
            if (state.draft != null) {
                AppBottomSheetState.hide()
            }
        }
    }
}

/**
 * MCP 服务器编辑弹层内容。
 *
 * 字段顺序与保存校验一致：基础连接信息、协议模式、认证方式与对应凭据区域、自定义请求头、
 * 测试结果与删除入口。非当前认证方式的输入项不展示，避免向服务器发送无关凭据。
 *
 * @param state 表单快照
 * @author Joker.X
 */
@Composable
private fun McpServerEditorSheetContent(state: McpEditorSheetState) {
    val settings = LocalAppSettings.current
    // 关闭动画期间草稿可能已置空，内容不再展示。
    val draft = state.draft ?: return
    // 字段级错误显示在对应输入框下方，请求头错误跟随请求头编辑区。
    val error = state.error
    val nameError = error?.takeIf { it.code == McpEditorErrorCode.NAME_REQUIRED }
        ?.let { mcpEditorErrorText(it) }
        .orEmpty()
    val urlError = error?.takeIf { it.code == McpEditorErrorCode.INVALID_URL }
        ?.let { mcpEditorErrorText(it) }
        .orEmpty()
    val headerError = error?.takeIf { it.headerIndex >= 0 }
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
        item(key = "mcp-editor-name") {
            AppInputView(
                value = draft.name,
                onValueChange = state.onNameChange,
                title = stringResource(AiImplRes.string.ai_mcp_name),
                enabled = !state.saving,
                showClearButton = true,
                errorMessage = nameError,
            )
        }
        item(key = "mcp-editor-url") {
            AppInputView(
                value = draft.url,
                onValueChange = state.onUrlChange,
                title = stringResource(AiImplRes.string.ai_mcp_url),
                enabled = !state.saving,
                showClearButton = true,
                errorMessage = urlError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        item(key = "mcp-editor-options") {
            // 协议与认证是同一组连接设置，收进设置行卡片；长选项在下拉菜单内完整展示。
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
                            enabled = !state.saving,
                            onSelectedIndexChange = { index ->
                                McpProtocolMode.values.getOrNull(index)?.let(state.onProtocolModeChange)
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
                            enabled = !state.saving && state.oauthFlow !is McpOAuthFlowState.Discovering &&
                                state.oauthFlow !is McpOAuthFlowState.WaitingForBrowser,
                            onSelectedIndexChange = { index ->
                                McpAuthorizationType.values.getOrNull(index)?.let(state.onAuthorizationTypeChange)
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
                    onValueChange = state.onTokenChange,
                    title = stringResource(
                        if (draft.isNew) AiImplRes.string.ai_mcp_token else AiImplRes.string.ai_mcp_update_token,
                    ),
                    enabled = !state.saving,
                    showClearButton = true,
                    showPasswordToggle = true,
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
            if (state.oauthFlow !is McpOAuthFlowState.Idle) {
                item(key = "mcp-editor-oauth-flow") {
                    McpOAuthEditorFlowCard(
                        flow = state.oauthFlow,
                        enabled = true,
                        onOpenBrowser = state.onOpenOAuthBrowser,
                        onCancel = state.onCancelOAuth,
                    )
                }
            }
            item(key = "mcp-editor-oauth-advanced") {
                McpOAuthAdvancedFields(
                    expanded = state.oauthAdvancedExpanded,
                    onToggleExpanded = state.onOAuthAdvancedToggle,
                    clientId = draft.oauthClientId,
                    onClientIdChange = state.onOAuthClientIdChange,
                    clientSecret = draft.oauthClientSecret,
                    onClientSecretChange = state.onOAuthClientSecretChange,
                    scope = draft.oauthScope,
                    onScopeChange = state.onOAuthScopeChange,
                    enabled = !state.saving && state.oauthFlow !is McpOAuthFlowState.Discovering &&
                        state.oauthFlow !is McpOAuthFlowState.WaitingForBrowser,
                )
            }
        }
        item(key = "mcp-editor-headers") {
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                McpHeaderEditor(
                    headers = draft.headers,
                    errorIndex = error?.headerIndex ?: -1,
                    expanded = state.headersExpanded,
                    enabled = !state.saving,
                    onExpandedChange = { expanded -> state.headersExpanded = expanded },
                    onAdd = state.onHeaderAdd,
                    onRemove = state.onHeaderRemove,
                    onNameChange = state.onHeaderNameChange,
                    onValueChange = state.onHeaderValueChange,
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
                state = state.testState,
                enabled = !state.saving,
                onTest = state.onTest,
            )
        }
        if (!draft.isNew) {
            item(key = "mcp-editor-delete") {
                AppButton(
                    text = stringResource(AiImplRes.string.ai_mcp_delete),
                    onClick = state.onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.saving,
                    style = AppButtonStyle.OUTLINED,
                )
            }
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

/**
 * 新增服务器默认形态预览。
 *
 * 展示未认证草稿的基础输入、设置行与测试入口，用于检查默认添加弹层的卡片层级与留白。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerEditorDialogAddPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    name = "Notes",
                    url = "https://notes.example.com/mcp",
                )
            },
        )
    }
}

/**
 * 编辑弹层浅色与深色预览。
 *
 * 展示 Bearer 认证编辑形态，用于检查设置行卡片、请求头分组、测试结果与删除入口排布。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerEditorDialogPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    serverId = "preview-server",
                    name = "Weather API",
                    url = "https://mcp.example.com/mcp",
                    token = "preview-token",
                    protocolMode = McpProtocolMode.LATEST,
                    authorizationType = McpAuthorizationType.BEARER,
                    headers = listOf(ProviderCustomHeader(name = "X-Tenant", value = "acme")),
                )
                headersExpanded = true
                testState = McpServerTestState.Success(
                    protocolVersion = McpProtocolMode.LATEST,
                    serverName = "Weather API",
                    toolCount = 4,
                )
            },
        )
    }
}

/**
 * 新增 OAuth 服务器展开高级选项预览。
 *
 * 展示折叠分组展开后的说明与三个凭据输入卡片，用于检查高级选项与基础输入卡片的同宽对齐。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerEditorDialogOAuthPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    name = "Notes",
                    url = "https://notes.example.com/mcp",
                    protocolMode = McpProtocolMode.LATEST,
                    authorizationType = McpAuthorizationType.OAUTH,
                    oauthClientId = "client-123",
                    oauthClientSecret = "preview-secret",
                    oauthScope = "notes:read notes:write",
                )
                oauthAdvancedExpanded = true
                oauthFlow = McpOAuthFlowState.Idle
            },
        )
    }
}

/**
 * 新增 OAuth 服务器校验错误预览。
 *
 * 展示名称为空时的字段内错误、折叠的高级选项与折叠的请求头分组，用于检查校验态层级。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerEditorDialogValidationPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    url = "https://notes.example.com/mcp",
                    authorizationType = McpAuthorizationType.OAUTH,
                )
                error = McpEditorError(McpEditorErrorCode.NAME_REQUIRED)
            },
        )
    }
}

/**
 * 编辑弹层连接测试进行中预览。
 *
 * 展示测试入口的进行中文案与禁用形态，用于检查测试状态与设置行的层级。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerEditorDialogTestingPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    serverId = "preview-server",
                    name = "Weather API",
                    url = "https://mcp.example.com/mcp",
                    authorizationType = McpAuthorizationType.NONE,
                )
                testState = McpServerTestState.Running
            },
        )
    }
}

/**
 * 编辑弹层 OAuth 授权等待预览。
 *
 * 展示等待浏览器回调时的状态说明、重新打开浏览器、取消与禁用高级选项的形态。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpServerEditorDialogOAuthWaitingPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    name = "Notes",
                    url = "https://notes.example.com/mcp",
                    authorizationType = McpAuthorizationType.OAUTH,
                )
                oauthFlow = McpOAuthFlowState.WaitingForBrowser("https://notes.example.com/oauth/authorize")
            },
        )
    }
}

/**
 * 窄屏中文展开高级选项预览。
 *
 * 320dp 宽度下检查长中文选项、高级选项标题说明与凭据输入标签的换行和卡片对齐。
 *
 * @author Joker.X
 */
@Preview(name = "Narrow zh Light", widthDp = 320, heightDp = 1400, locale = "zh", showBackground = true)
@Preview(
    name = "Narrow zh Dark",
    widthDp = 320,
    heightDp = 1400,
    locale = "zh",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun McpServerEditorDialogNarrowZhPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    name = "行程笔记",
                    url = "https://notes.example.com/mcp",
                    protocolMode = McpProtocolMode.LATEST,
                    authorizationType = McpAuthorizationType.OAUTH,
                    oauthScope = "notes:read notes:write",
                )
                oauthAdvancedExpanded = true
            },
        )
    }
}

/**
 * 窄屏中文 OAuth 授权等待预览。
 *
 * 320dp 宽度下检查等待说明、重新打开浏览器与取消操作在中文字号下的换行和可点区域。
 *
 * @author Joker.X
 */
@Preview(name = "Narrow zh waiting Light", widthDp = 320, heightDp = 1400, locale = "zh", showBackground = true)
@Preview(
    name = "Narrow zh waiting Dark",
    widthDp = 320,
    heightDp = 1400,
    locale = "zh",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun McpServerEditorDialogNarrowZhWaitingPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    name = "行程笔记",
                    url = "https://notes.example.com/mcp",
                    authorizationType = McpAuthorizationType.OAUTH,
                )
                oauthFlow = McpOAuthFlowState.WaitingForBrowser("https://notes.example.com/oauth/authorize")
            },
        )
    }
}

/**
 * 窄屏英文编辑预览。
 *
 * 320dp 宽度下检查较长的协议与认证取值、请求头分组说明、测试结果摘要与删除按钮。
 *
 * @author Joker.X
 */
@Preview(name = "Narrow en Light", widthDp = 320, heightDp = 1400, locale = "en", showBackground = true)
@Preview(
    name = "Narrow en Dark",
    widthDp = 320,
    heightDp = 1400,
    locale = "en",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun McpServerEditorDialogNarrowEnPreview() {
    AppTheme {
        McpServerEditorSheetContent(
            state = McpEditorSheetState().apply {
                draft = McpServerEditorDraft(
                    serverId = "preview-server",
                    name = "Weather API",
                    url = "https://mcp.example.com/mcp",
                    protocolMode = McpProtocolMode.LATEST,
                    authorizationType = McpAuthorizationType.BEARER,
                    token = "preview-token",
                    headers = listOf(ProviderCustomHeader(name = "X-Tenant", value = "acme")),
                )
                headersExpanded = true
                testState = McpServerTestState.Success(
                    protocolVersion = McpProtocolMode.LATEST,
                    serverName = "Weather API",
                    toolCount = 42,
                )
            },
        )
    }
}
