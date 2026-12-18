package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.annotation.ComponentPreview
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewDark
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.adaptive.bp
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.core.ui.component.button.AppIconButton
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ProviderAccountSummary
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.navigation.AiNavigator
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.ProviderCustomBodySection
import com.joker.defthand.feature.ai.impl.component.ProviderHeadersSection
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.ProviderFormNotice
import com.joker.defthand.feature.ai.impl.model.providerProfiles
import com.joker.defthand.feature.ai.impl.state.ProviderEditorUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderEditorViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderLoginPhase

/**
 * 供应商连接表单路由入口。
 *
 * 逐项收集页面阶段、表单草稿、保存与测试状态、字段错误、账号登录状态，再将事件绑定到 ViewModel。
 *
 * @param navKey 导航参数，携带待编辑配置标识或新增时的服务商标识
 * @param viewModel 表单页 ViewModel
 */
@Composable
internal fun ProviderEditorRoute(
    navKey: AiRoutes.ProviderEditor,
    viewModel: ProviderEditorViewModel = hiltViewModel<ProviderEditorViewModel, ProviderEditorViewModel.Factory>(
        creationCallback = { factory -> factory.create(navKey) },
    ),
) {
    // 页面阶段：草稿准备中 / 已就绪 / 配置已不存在。
    val uiState by viewModel.uiState.collectAsState()
    // 连接表单草稿。
    val draft by viewModel.draft.collectAsState()
    // 保存是否进行中。
    val isSaving by viewModel.isSaving.collectAsState()
    // 连接测试是否进行中。
    val isTesting by viewModel.isTesting.collectAsState()
    // 表单内提示。
    val notice by viewModel.notice.collectAsState()
    // 字段级校验错误。
    val fieldErrors by viewModel.fieldErrors.collectAsState()
    // 订阅账号摘要。
    val account by viewModel.account.collectAsState()
    // 账号登录阶段。
    val loginPhase by viewModel.loginPhase.collectAsState()
    // 待完成的授权提示。
    val loginPrompt by viewModel.loginPrompt.collectAsState()
    // 账号状态说明。
    val loginMessage by viewModel.loginMessage.collectAsState()
    // 当前连接的模型计数：已启用数量与总数。
    val modelCounts by viewModel.modelCounts.collectAsState()

    ProviderEditorScreen(
        uiState = uiState,
        draft = draft,
        isNew = viewModel.isNew,
        isSaving = isSaving,
        isTesting = isTesting,
        notice = notice,
        fieldErrors = fieldErrors,
        account = account,
        loginPhase = loginPhase,
        loginPrompt = loginPrompt,
        loginMessage = loginMessage,
        enabledModels = modelCounts.first,
        totalModels = modelCounts.second,
        onRetry = viewModel::onRetry,
        onNameChange = viewModel::onNameChange,
        onProtocolChange = viewModel::onProtocolChange,
        onAuthModeChange = viewModel::onAuthModeChange,
        onBaseUrlChange = viewModel::onBaseUrlChange,
        onApiKeyChange = viewModel::onApiKeyChange,
        onAnthropicVersionChange = viewModel::onAnthropicVersionChange,
        onWebSearchChange = viewModel::onWebSearchChange,
        onVertexProjectChange = viewModel::onVertexProjectChange,
        onVertexLocationChange = viewModel::onVertexLocationChange,
        onAddHeader = viewModel::onAddHeader,
        onRemoveHeader = viewModel::onRemoveHeader,
        onHeaderNameChange = viewModel::onHeaderNameChange,
        onHeaderValueChange = viewModel::onHeaderValueChange,
        onCustomBodyChange = viewModel::onCustomBodyChange,
        onFormatCustomBody = viewModel::onFormatCustomBody,
        onSystemPromptChange = viewModel::onSystemPromptChange,
        onEnabledChange = viewModel::onEnabledChange,
        onTestConnection = viewModel::onTestConnection,
        onSave = viewModel::onSave,
        onDelete = viewModel::onDelete,
        onLogin = viewModel::onLogin,
        onCancelLogin = viewModel::onCancelLogin,
        onDisconnect = viewModel::onDisconnect,
        onOpenBrowser = viewModel::onOpenBrowser,
        onManageUsage = viewModel::onManageUsage,
    )
}

/**
 * 供应商连接表单页面骨架。
 *
 * @param uiState 页面阶段
 * @param draft 表单草稿
 * @param isNew 是否为新增模式
 * @param isSaving 保存是否进行中
 * @param isTesting 连接测试是否进行中
 * @param notice 表单内提示
 * @param fieldErrors 字段级校验错误
 * @param account 订阅账号摘要
 * @param loginPhase 账号登录阶段
 * @param loginPrompt 待完成的授权提示
 * @param loginMessage 账号状态说明
 * @param onRetry 读取失败重试
 * @param onNameChange 名称变化
 * @param onProtocolChange 协议变化
 * @param onAuthModeChange 认证方式变化
 * @param onBaseUrlChange 地址变化
 * @param onApiKeyChange API Key 变化
 * @param onAnthropicVersionChange Anthropic 版本变化
 * @param onWebSearchChange 联网搜索开关变化
 * @param onVertexProjectChange 项目标识变化
 * @param onVertexLocationChange 地域变化
 * @param onAddHeader 添加请求头
 * @param onRemoveHeader 删除请求头
 * @param onHeaderNameChange 请求头名称变化
 * @param onHeaderValueChange 请求头取值变化
 * @param onCustomBodyChange 自定义请求体变化
 * @param onFormatCustomBody 格式化自定义请求体
 * @param onSystemPromptChange 系统提示变化
 * @param onEnabledChange 启用开关变化
 * @param onTestConnection 测试连接
 * @param onSave 保存
 * @param onDelete 删除
 * @param onLogin 发起登录
 * @param onCancelLogin 取消登录
 * @param onDisconnect 断开登录
 * @param onOpenBrowser 打开浏览器授权
 * @param onManageUsage 管理订阅用量
 */
@Composable
internal fun ProviderEditorScreen(
    uiState: ProviderEditorUiState = ProviderEditorUiState.Loading,
    draft: ProviderConfigDraft = ProviderConfigDraft(),
    isNew: Boolean = true,
    isSaving: Boolean = false,
    isTesting: Boolean = false,
    notice: ProviderFormNotice? = null,
    fieldErrors: Map<String, String> = emptyMap(),
    account: ProviderAccountSummary? = null,
    loginPhase: ProviderLoginPhase = ProviderLoginPhase.IDLE,
    loginPrompt: ProviderLoginPrompt? = null,
    loginMessage: String? = null,
    enabledModels: Int = 0,
    totalModels: Int = 0,
    initialHeadersExpanded: Boolean = false,
    initialBodyExpanded: Boolean = false,
    previewScrollIndex: Int = 0,
    onRetry: () -> Unit = {},
    onNameChange: (String) -> Unit = {},
    onProtocolChange: (ApiProtocol) -> Unit = {},
    onAuthModeChange: (String) -> Unit = {},
    onBaseUrlChange: (String) -> Unit = {},
    onApiKeyChange: (String) -> Unit = {},
    onAnthropicVersionChange: (String) -> Unit = {},
    onWebSearchChange: (Boolean) -> Unit = {},
    onVertexProjectChange: (String) -> Unit = {},
    onVertexLocationChange: (String) -> Unit = {},
    onAddHeader: () -> Unit = {},
    onRemoveHeader: (Int) -> Unit = {},
    onHeaderNameChange: (Int, String) -> Unit = { _, _ -> },
    onHeaderValueChange: (Int, String) -> Unit = { _, _ -> },
    onCustomBodyChange: (String) -> Unit = {},
    onFormatCustomBody: () -> Unit = {},
    onSystemPromptChange: (String) -> Unit = {},
    onEnabledChange: (Boolean) -> Unit = {},
    onTestConnection: () -> Unit = {},
    onSave: () -> Unit = {},
    onDelete: () -> Unit = {},
    onLogin: () -> Unit = {},
    onCancelLogin: () -> Unit = {},
    onDisconnect: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onManageUsage: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(
            if (isNew) AiImplRes.string.ai_provider_form_new else AiImplRes.string.ai_provider_form_edit,
        ),
        onBackClick = { navigateBack() },
        useLargeTopBar = previewScrollIndex == 0,
        // 表单列表自行消费 Scaffold 内边距。
        contentShouldConsumePadding = true,
    ) { paddingValues ->
        when (uiState) {
            ProviderEditorUiState.Loading -> PageLoading()
            ProviderEditorUiState.Error -> EmptyError(
                message = AiImplRes.string.ai_provider_load_failed,
                subtitle = null,
                onRetryClick = onRetry,
            )
            ProviderEditorUiState.Success -> ProviderEditorContent(
                contentPadding = paddingValues,
                draft = draft,
                isSaving = isSaving,
                isTesting = isTesting,
                notice = notice,
                fieldErrors = fieldErrors,
                account = account,
                loginPhase = loginPhase,
                loginPrompt = loginPrompt,
                loginMessage = loginMessage,
                enabledModels = enabledModels,
                totalModels = totalModels,
                initialHeadersExpanded = initialHeadersExpanded,
                initialBodyExpanded = initialBodyExpanded,
                previewScrollIndex = previewScrollIndex,
                onNameChange = onNameChange,
                onProtocolChange = onProtocolChange,
                onAuthModeChange = onAuthModeChange,
                onBaseUrlChange = onBaseUrlChange,
                onApiKeyChange = onApiKeyChange,
                onAnthropicVersionChange = onAnthropicVersionChange,
                onWebSearchChange = onWebSearchChange,
                onVertexProjectChange = onVertexProjectChange,
                onVertexLocationChange = onVertexLocationChange,
                onAddHeader = onAddHeader,
                onRemoveHeader = onRemoveHeader,
                onHeaderNameChange = onHeaderNameChange,
                onHeaderValueChange = onHeaderValueChange,
                onCustomBodyChange = onCustomBodyChange,
                onFormatCustomBody = onFormatCustomBody,
                onSystemPromptChange = onSystemPromptChange,
                onEnabledChange = onEnabledChange,
                onTestConnection = onTestConnection,
                onSave = onSave,
                onDelete = onDelete,
                onLogin = onLogin,
                onCancelLogin = onCancelLogin,
                onDisconnect = onDisconnect,
                onOpenBrowser = onOpenBrowser,
                onManageUsage = onManageUsage,
            )
        }
    }
}

/**
 * 供应商连接表单内容。
 *
 * 按连接配置、认证、模型管理入口、请求扩展与偏好分组；协议相关字段由草稿能力决定显隐。
 *
 * @param contentPadding 页面安全区内边距
 * @param draft 表单草稿
 * @param isSaving 保存是否进行中
 * @param isTesting 连接测试是否进行中
 * @param notice 表单内提示
 * @param fieldErrors 字段级校验错误
 * @param account 订阅账号摘要
 * @param loginPhase 账号登录阶段
 * @param loginPrompt 待完成的授权提示
 * @param loginMessage 账号状态说明
 * @param onNameChange 名称变化
 * @param onProtocolChange 协议变化
 * @param onAuthModeChange 认证方式变化
 * @param onBaseUrlChange 地址变化
 * @param onApiKeyChange API Key 变化
 * @param onAnthropicVersionChange Anthropic 版本变化
 * @param onWebSearchChange 联网搜索开关变化
 * @param onVertexProjectChange 项目标识变化
 * @param onVertexLocationChange 地域变化
 * @param onAddHeader 添加请求头
 * @param onRemoveHeader 删除请求头
 * @param onHeaderNameChange 请求头名称变化
 * @param onHeaderValueChange 请求头取值变化
 * @param onCustomBodyChange 自定义请求体变化
 * @param onFormatCustomBody 格式化自定义请求体
 * @param onSystemPromptChange 系统提示变化
 * @param onEnabledChange 启用开关变化
 * @param onTestConnection 测试连接
 * @param onSave 保存
 * @param onDelete 删除
 * @param onLogin 发起登录
 * @param onCancelLogin 取消登录
 * @param onDisconnect 断开登录
 * @param onOpenBrowser 打开浏览器授权
 * @param onManageUsage 管理订阅用量
 */
@Composable
private fun ProviderEditorContent(
    contentPadding: PaddingValues,
    draft: ProviderConfigDraft,
    isSaving: Boolean,
    isTesting: Boolean,
    notice: ProviderFormNotice?,
    fieldErrors: Map<String, String>,
    account: ProviderAccountSummary?,
    loginPhase: ProviderLoginPhase,
    loginPrompt: ProviderLoginPrompt?,
    loginMessage: String?,
    enabledModels: Int,
    totalModels: Int,
    initialHeadersExpanded: Boolean,
    initialBodyExpanded: Boolean,
    previewScrollIndex: Int,
    onNameChange: (String) -> Unit,
    onProtocolChange: (ApiProtocol) -> Unit,
    onAuthModeChange: (String) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onAnthropicVersionChange: (String) -> Unit,
    onWebSearchChange: (Boolean) -> Unit,
    onVertexProjectChange: (String) -> Unit,
    onVertexLocationChange: (String) -> Unit,
    onAddHeader: () -> Unit,
    onRemoveHeader: (Int) -> Unit,
    onHeaderNameChange: (Int, String) -> Unit,
    onHeaderValueChange: (Int, String) -> Unit,
    onCustomBodyChange: (String) -> Unit,
    onFormatCustomBody: () -> Unit,
    onSystemPromptChange: (String) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onTestConnection: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onLogin: () -> Unit,
    onCancelLogin: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenBrowser: () -> Unit,
    onManageUsage: () -> Unit,
) {
    // 可选协议按当前服务商与新增状态计算，已保存内置服务商限定其官方协议族。
    val protocols = draft.allowedProtocols
    val protocolIndex = protocols.indexOf(draft.protocol).coerceAtLeast(0)
    val protocolLabels = protocols.map { apiProtocolLabel(it) }
    // 认证方式仅在服务商提供账号通道时展示，选项固定为 API Key 与对应订阅登录。
    val accountMode = draft.accountAuthMode?.takeIf { draft.accountLoginSupported }
    val authModes = listOf(ProviderAuthModes.API_KEY) + listOfNotNull(accountMode)
    val authLabels = listOf(
        stringResource(AiImplRes.string.ai_provider_auth_api_key),
        stringResource(AiImplRes.string.ai_provider_auth_account),
    )
    // 请求头与请求体展开状态由页面持有，切换协议保留编辑区展开状态。
    var headersExpanded by remember { mutableStateOf(initialHeadersExpanded) }
    var bodyExpanded by remember { mutableStateOf(initialBodyExpanded) }
    // 预览定位状态：正式页面从顶部开始，预览可定位到请求扩展区并结合小标题栏展示。
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = previewScrollIndex)
    // 宽窗口加宽左右内边距，避免输入卡片横向过长。
    val horizontalPadding = bp(
        xs = SpaceHorizontalMedium,
        sm = SpaceHorizontalMedium,
        md = SpaceHorizontalXLarge,
        lg = SpaceHorizontalXLarge,
    )
    MiuixPageLazyColumn(
        state = listState,
        contentPadding = contentPadding,
        horizontalPadding = horizontalPadding,
        bottomSafeArea = false,
    ) {
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_connection, topSpacing = 0.dp)
        }
        item {
            AppInputView(
                value = draft.providerName,
                onValueChange = onNameChange,
                title = stringResource(AiImplRes.string.ai_provider_name),
                showClearButton = true,
            )
        }
        if (!draft.isOAuth && protocols.size > 1) {
            item {
                AppCard {
                    AppDropdownPreference(
                        title = stringResource(AiImplRes.string.ai_provider_protocol),
                        items = protocolLabels,
                        selectedIndex = protocolIndex,
                        onSelectedIndexChange = { index ->
                            protocols.getOrNull(index)?.let(onProtocolChange)
                        },
                    )
                }
            }
        }
        if (accountMode != null) {
            item {
                AppCard {
                    AppDropdownPreference(
                        title = stringResource(AiImplRes.string.ai_provider_auth_method),
                        items = authLabels,
                        selectedIndex = if (draft.isOAuth) 1 else 0,
                        onSelectedIndexChange = { index ->
                            authModes.getOrNull(index)?.let(onAuthModeChange)
                        },
                    )
                }
            }
        }
        if (draft.isOAuth && !draft.accountLoginSupported) {
            item {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_login_unavailable),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        } else if (draft.isOAuth) {
            item {
                ProviderAccountSummaryCard(
                    draft = draft,
                    account = account,
                    loginPhase = loginPhase,
                    loginPrompt = loginPrompt,
                    message = loginMessage,
                    onOpenBrowser = onOpenBrowser,
                    onManageUsage = onManageUsage,
                    onLogin = onLogin,
                    onCancelLogin = onCancelLogin,
                    onDisconnect = onDisconnect,
                )
            }
        } else {
            item {
                AppInputView(
                    value = draft.baseUrl,
                    onValueChange = onBaseUrlChange,
                    title = stringResource(AiImplRes.string.ai_provider_base_url),
                    label = stringResource(AiImplRes.string.ai_provider_base_url_example, draft.protocol.placeholderBaseUrl),
                    showClearButton = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            draft.endpointPreview?.let { preview ->
                item {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_provider_endpoint_preview, preview),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                    )
                }
            }
            item {
                AppInputView(
                    value = draft.apiKey,
                    onValueChange = onApiKeyChange,
                    title = stringResource(AiImplRes.string.ai_provider_api_key),
                    showClearButton = true,
                    showPasswordToggle = true,
                    errorMessage = fieldErrors["apiKey"].orEmpty(),
                )
            }
            if (draft.supportsVertexConfig) {
                item {
                    AppInputView(
                        value = draft.vertexProject,
                        onValueChange = onVertexProjectChange,
                        title = stringResource(AiImplRes.string.ai_provider_vertex_project),
                    )
                }
                item {
                    AppInputView(
                        value = draft.vertexLocation,
                        onValueChange = onVertexLocationChange,
                        title = stringResource(AiImplRes.string.ai_provider_vertex_location),
                    )
                }
                item {
                    AppText(
                        text = if (fieldErrors["vertex"].isNullOrBlank()) {
                            stringResource(AiImplRes.string.ai_provider_vertex_hint)
                        } else {
                            fieldErrors["vertex"].orEmpty()
                        },
                        level = AppTextLevel.CAPTION,
                        color = if (fieldErrors["vertex"].isNullOrBlank()) AppColors.onSurfaceVariantSummary else AppColors.error,
                        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                    )
                }
            }
            if (draft.supportsAnthropicVersion) {
                item {
                    AppInputView(
                        value = draft.anthropicVersion,
                        onValueChange = onAnthropicVersionChange,
                        title = "anthropic-version",
                        showClearButton = true,
                    )
                }
            }
        }
        if (draft.supportsHostedWebSearch && !draft.isOAuth) {
            item {
                AppCard {
                    AppSwitchPreference(
                        title = stringResource(
                            if (draft.protocol.isGemini) AiImplRes.string.ai_provider_google_search else AiImplRes.string.ai_provider_web_search,
                        ),
                        checked = draft.hostedWebSearchEnabled,
                        onCheckedChange = onWebSearchChange,
                    )
                }
            }
        }
        item {
            AppCard {
                AppBasicComponent(
                    title = stringResource(
                        if (isTesting) AiImplRes.string.ai_provider_testing else AiImplRes.string.ai_provider_test,
                    ),
                    enabled = !isTesting,
                    onClick = onTestConnection,
                )
            }
        }
        if (!draft.isNew) {
            item {
                AppCard {
                    AppBasicComponent(
                        title = stringResource(AiImplRes.string.ai_provider_models_title),
                        summary = stringResource(
                            AiImplRes.string.ai_provider_models_summary,
                            enabledModels,
                            totalModels,
                        ),
                        onClick = { AiNavigator.toProviderModels(configId = draft.configId) },
                    )
                }
            }
        }
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_headers)
        }
        item {
            ProviderHeadersSection(
                headers = draft.customHeaders,
                expanded = headersExpanded,
                onExpandedChange = { headersExpanded = it },
                onAdd = onAddHeader,
                onRemove = onRemoveHeader,
                onNameChange = onHeaderNameChange,
                onValueChange = onHeaderValueChange,
                errorMessage = fieldErrors["headers"],
            )
        }
        item {
            ProviderCustomBodySection(
                customBodyJson = draft.customBodyJson,
                expanded = bodyExpanded,
                onExpandedChange = { bodyExpanded = it },
                onValueChange = onCustomBodyChange,
                onFormat = onFormatCustomBody,
            )
        }
        if (fieldErrors["customBody"] != null) {
            item {
                AppText(
                    text = fieldErrors["customBody"].orEmpty(),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_policy)
        }
        item {
            AppCard {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_provider_enabled),
                    summary = stringResource(AiImplRes.string.ai_provider_enabled_summary),
                    checked = draft.enabled,
                    onCheckedChange = onEnabledChange,
                )
            }
        }
        item {
            AppInputView(
                value = draft.systemPrompt,
                onValueChange = onSystemPromptChange,
                title = stringResource(AiImplRes.string.ai_provider_system_prompt),
                label = stringResource(AiImplRes.string.ai_provider_system_prompt_hint),
                singleLine = false,
            )
        }
        if (notice != null) {
            item {
                AppText(
                    text = notice.message,
                    level = AppTextLevel.SECONDARY,
                    color = if (notice.success) AppColors.primary else AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        item {
            AppButton(
                text = stringResource(
                    if (isSaving) AiImplRes.string.ai_provider_saving else AiImplRes.string.ai_provider_save,
                ),
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
                style = AppButtonStyle.FILLED,
            )
        }
        if (!draft.isNew) {
            item {
                AppButton(
                    text = stringResource(AiImplRes.string.ai_provider_delete),
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    style = AppButtonStyle.OUTLINED,
                )
            }
        }
    }
}

/**
 * 订阅账号摘要卡片。
 *
 * @param draft 当前草稿
 * @param account 账号摘要
 * @param loginPhase 登录阶段
 * @param loginPrompt 待完成授权提示
 * @param message 账号状态说明
 * @param onOpenBrowser 打开浏览器
 * @param onManageUsage 管理用量
 * @param onLogin 发起登录
 * @param onCancelLogin 取消登录
 * @param onDisconnect 断开登录
 */
@Composable
private fun ProviderAccountSummaryCard(
    draft: ProviderConfigDraft,
    account: ProviderAccountSummary?,
    loginPhase: ProviderLoginPhase,
    loginPrompt: ProviderLoginPrompt?,
    message: String?,
    onOpenBrowser: () -> Unit,
    onManageUsage: () -> Unit,
    onLogin: () -> Unit,
    onCancelLogin: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val grok = draft.authMode == ProviderAuthModes.XAI_GROK
    val loggedIn = account != null && !account.needsReauthentication
    val needsLogin = !loggedIn || !account.planEnabled
    val brand = if (grok) "Grok" else "Codex"
    val title = account?.email ?: account?.displayName ?: stringResource(
        if (grok) AiImplRes.string.ai_provider_account_grok else AiImplRes.string.ai_provider_account_codex,
    )
    val summary = message ?: when (loginPhase) {
        ProviderLoginPhase.SAVING -> stringResource(AiImplRes.string.ai_provider_login_saving)
        ProviderLoginPhase.AUTHORIZING -> stringResource(
            if (loginPrompt == null) AiImplRes.string.ai_provider_login_preparing else AiImplRes.string.ai_provider_login_prompt,
        )
        ProviderLoginPhase.SYNCING -> stringResource(AiImplRes.string.ai_provider_login_syncing)
        ProviderLoginPhase.DISCONNECTING -> stringResource(AiImplRes.string.ai_provider_logout_done)
        ProviderLoginPhase.IDLE -> when {
            account == null -> stringResource(
                if (grok) AiImplRes.string.ai_provider_login_hint_grok else AiImplRes.string.ai_provider_login_hint_codex,
            )
            account.needsReauthentication -> stringResource(AiImplRes.string.ai_provider_login_reauth)
            !account.planEnabled -> stringResource(AiImplRes.string.ai_provider_login_plan_disabled)
            else -> stringResource(AiImplRes.string.ai_provider_logged_in)
        }
    }
    val busy = loginPhase != ProviderLoginPhase.IDLE
    AppCard {
        AppListGroup {
            item {
                AppBasicComponent(title = title, summary = summary)
            }
            loginPrompt?.userCode?.let { code ->
                item {
                    AppText(
                        text = code,
                        level = AppTextLevel.TITLE,
                        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                    )
                }
            }
            item {
                AppRow(modifier = Modifier.fillMaxWidth().padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall)) {
                    if (busy) {
                        if (loginPrompt != null) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_provider_open_browser),
                                onClick = onOpenBrowser,
                                tone = AppTextButtonTone.PRIMARY,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (loginPhase in setOf(ProviderLoginPhase.SAVING, ProviderLoginPhase.AUTHORIZING, ProviderLoginPhase.SYNCING)) {
                            AppTextButton(
                                text = stringResource(com.joker.defthand.feature.ai.api.R.string.ai_action_cancel),
                                onClick = onCancelLogin,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        if (needsLogin) {
                            AppTextButton(
                                text = stringResource(if (loggedIn) AiImplRes.string.ai_provider_reauthorize else if (grok) AiImplRes.string.ai_provider_auth_grok else AiImplRes.string.ai_provider_auth_codex),
                                onClick = onLogin,
                                tone = AppTextButtonTone.PRIMARY,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (!grok) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_provider_manage_usage),
                                onClick = onManageUsage,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (loggedIn) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_provider_sign_out),
                                onClick = onDisconnect,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 协议展示文案。
 *
 * @param protocol 线协议
 * @return 本地化协议名称
 */
@Composable
internal fun apiProtocolLabel(protocol: ApiProtocol): String = stringResource(
    when (protocol) {
        ApiProtocol.ANTHROPIC_MESSAGES -> AiImplRes.string.ai_provider_protocol_anthropic_messages
        ApiProtocol.OPENAI_RESPONSES -> AiImplRes.string.ai_provider_protocol_openai_responses
        ApiProtocol.OPENAI_CHAT_COMPLETIONS -> AiImplRes.string.ai_provider_protocol_openai_chat
        ApiProtocol.GEMINI_INTERACTIONS -> AiImplRes.string.ai_provider_protocol_gemini_interactions
        ApiProtocol.GEMINI_GENERATE_CONTENT -> AiImplRes.string.ai_provider_protocol_gemini_generate
        ApiProtocol.GEMINI_VERTEX_AI -> AiImplRes.string.ai_provider_protocol_vertex_ai
    },
)

internal class ProviderEditorPreviewParameterProvider : PreviewParameterProvider<ProviderEditorDraftScenario> {
    /** 覆盖 OpenAI Responses 与 Vertex AI 两种连接。 */
    override val values: Sequence<ProviderEditorDraftScenario>
        get() = sequenceOf(
            ProviderEditorDraftScenario(
                draft = openAiKeyDraft(),
                enabledModels = 2,
                totalModels = 3,
            ),
            ProviderEditorDraftScenario(
                draft = vertexDraft(),
                fieldErrors = mapOf("vertex" to "Vertex AI endpoint, project or location is invalid"),
            ),
            ProviderEditorDraftScenario(
                draft = anthropicDraft(),
                initialHeadersExpanded = true,
                initialBodyExpanded = true,
                previewScrollIndex = 9,
            ),
        )
}

/** 预览场景：一份连接草稿及可选的校验与展开状态。 */
internal data class ProviderEditorDraftScenario(
    val draft: ProviderConfigDraft,
    val enabledModels: Int = 0,
    val totalModels: Int = 0,
    val fieldErrors: Map<String, String> = emptyMap(),
    val account: ProviderAccountSummary? = null,
    val loginPhase: ProviderLoginPhase = ProviderLoginPhase.IDLE,
    val loginPrompt: ProviderLoginPrompt? = null,
    val initialHeadersExpanded: Boolean = false,
    val initialBodyExpanded: Boolean = false,
    val previewScrollIndex: Int = 0,
)

/** 预览用 OpenAI Responses 连接。 */
internal fun openAiKeyDraft(): ProviderConfigDraft = ProviderConfigDraft(
    configId = "preview-openai",
    providerId = "builtin-openai",
    providerName = "OpenAI · API Key",
    providerType = ProviderTypes.OPENAI_COMPATIBLE,
    providerSourceType = "openai",
    protocol = ApiProtocol.OPENAI_RESPONSES,
    baseUrl = "https://api.openai.com/v1",
    apiKey = "sk-preview-secret",
    enabled = true,
)

/** 预览用 Vertex AI 连接。 */
internal fun vertexDraft(): ProviderConfigDraft = ProviderConfigDraft(
    configId = "preview-vertex",
    providerId = "builtin-gemini",
    providerName = "Gemini · Vertex AI",
    providerType = ProviderTypes.GEMINI,
    providerSourceType = "gemini",
    protocol = ApiProtocol.GEMINI_VERTEX_AI,
    baseUrl = "https://aiplatform.googleapis.com/v1beta1",
    apiKey = "google-preview",
    vertexProject = "demo-project",
    vertexLocation = "us-central1",
    enabled = true,
)

/** 预览用 Anthropic Messages 连接，带请求头与请求体。 */
internal fun anthropicDraft(): ProviderConfigDraft = ProviderConfigDraft(
    configId = "preview-anthropic",
    providerId = "builtin-anthropic",
    providerName = "Anthropic",
    providerType = ProviderTypes.ANTHROPIC,
    providerSourceType = "anthropic",
    protocol = ApiProtocol.ANTHROPIC_MESSAGES,
    baseUrl = "https://api.anthropic.com",
    apiKey = "sk-ant-preview",
    anthropicVersion = "2023-06-01",
    customHeaders = listOf(ProviderCustomHeader("X-Trace-Id", "trace-preview")),
    customBodyJson = """{"temperature": 0.7, "top_p": 0.9}""",
    enabled = true,
)

/** 账号未登录或等待授权码的预览草稿。 */
internal fun accountLoginDraft(mode: String): ProviderConfigDraft = ProviderConfigDraft(
    providerId = if (mode == ProviderAuthModes.XAI_GROK) "builtin-xai" else "builtin-openai",
    providerName = if (mode == ProviderAuthModes.XAI_GROK) "xAI · Grok account" else "OpenAI · Codex account",
).withAuthMode(mode)

/**
 * 供应商表单浅色预览：OpenAI API Key、Vertex 校验错误、Anthropic 展开的 Headers/Custom Body。
 *
 * @param scenario 预览场景
 */
@ScreenPreview
@Composable
private fun ProviderEditorScreenPreview(
    @PreviewParameter(ProviderEditorPreviewParameterProvider::class) scenario: ProviderEditorDraftScenario,
) {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = scenario.draft,
            enabledModels = scenario.enabledModels,
            totalModels = scenario.totalModels,
            fieldErrors = scenario.fieldErrors,
            initialHeadersExpanded = scenario.initialHeadersExpanded,
            initialBodyExpanded = scenario.initialBodyExpanded,
            previewScrollIndex = scenario.previewScrollIndex,
        )
    }
}

/**
 * 供应商表单深色预览。
 *
 * @param scenario 预览场景
 */
@ScreenPreviewDark
@Composable
private fun ProviderEditorScreenPreviewDark(
    @PreviewParameter(ProviderEditorPreviewParameterProvider::class) scenario: ProviderEditorDraftScenario,
) {
    AppTheme(darkTheme = true) {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = scenario.draft,
            enabledModels = scenario.enabledModels,
            totalModels = scenario.totalModels,
            fieldErrors = scenario.fieldErrors,
            initialHeadersExpanded = scenario.initialHeadersExpanded,
            initialBodyExpanded = scenario.initialBodyExpanded,
            previewScrollIndex = scenario.previewScrollIndex,
        )
    }
}

/**
 * 订阅账号未登录（Grok）状态浅色预览。
 */
@ComponentPreview
@Composable
private fun ProviderEditorAccountPreview() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = accountLoginDraft(ProviderAuthModes.XAI_GROK),
            account = null,
            loginPhase = ProviderLoginPhase.IDLE,
        )
    }
}

/**
 * 订阅账号等待用户输入授权码状态深色预览。
 */
@ComponentPreviewDark
@Composable
private fun ProviderEditorAccountPreviewDark() {
    AppTheme(darkTheme = true) {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = accountLoginDraft(ProviderAuthModes.XAI_GROK),
            loginPhase = ProviderLoginPhase.AUTHORIZING,
            loginPrompt = ProviderLoginPrompt("https://accounts.x.ai/device", userCode = "ABCD-1234"),
        )
    }
}
