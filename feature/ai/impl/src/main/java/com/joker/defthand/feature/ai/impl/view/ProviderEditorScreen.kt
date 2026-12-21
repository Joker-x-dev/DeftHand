package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.joker.defthand.core.base.form.FormConfirmation
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.component.AppRow
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.form.AppFormAsyncAction
import com.joker.defthand.core.ui.component.form.AppFormScaffold
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.list.animatedPageItem
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppDropdownPreference
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.R as AiRes
import com.joker.defthand.feature.ai.api.model.agent.ApiProtocol
import com.joker.defthand.feature.ai.api.model.agent.ModelReasoningCapabilities
import com.joker.defthand.feature.ai.api.model.agent.ProviderAccountSummary
import com.joker.defthand.feature.ai.api.model.agent.ProviderAuthModes
import com.joker.defthand.feature.ai.api.model.agent.ProviderLoginPrompt
import com.joker.defthand.feature.ai.api.model.agent.ProviderSourceTypes
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.ProviderCustomBodySection
import com.joker.defthand.feature.ai.impl.component.ProviderHeadersSection
import com.joker.defthand.feature.ai.impl.component.ProviderModelField
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.model.ProviderEditorField
import com.joker.defthand.feature.ai.impl.model.ProviderFormNotice
import com.joker.defthand.feature.ai.impl.state.ProviderEditorUiState
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderAction
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderEditorViewModel
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderLoginPhase

/**
 * 供应商表单页路由入口。
 *
 * 页面自行托管 [ProviderEditorViewModel]，按导航参数加载草稿后逐项收集页面阶段、表单业务状态、
 * 模型候选与账号登录状态，再把事件回传到 ViewModel；保存成功后由 ViewModel 返回列表。
 *
 * @param navKey 导航参数，携带待编辑配置标识或新增时的服务商标识
 * @param viewModel 表单页 ViewModel
 * @author Joker.X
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
    // 表单草稿：连接、当前模型、请求头与偏好策略的全部输入。
    val draft by viewModel.draft.collectAsState()
    // 保存是否进行中。
    val saving by viewModel.saving.collectAsState()
    // 两个探测入口共享互斥状态，只有所属入口显示进度。
    val operation by viewModel.activeAction.collectAsState()
    DisposableEffect(viewModel) { onDispose { viewModel.cancelFormAction() } }
    // 表单内提示：校验失败原因或连接测试结果。
    val notice by viewModel.notice.collectAsState()
    // 字段级校验错误。
    val fieldErrors by viewModel.fieldErrors.collectAsState()
    // 未保存修改标记。
    val dirty by viewModel.isDirty.collectAsState()
    // 当前等待确认的重置或放弃操作。
    val confirmation by viewModel.confirmation.collectAsState()
    // 已拉取或已保存的模型标识候选。
    val models by viewModel.models.collectAsState()
    // 订阅账号摘要。
    val account by viewModel.account.collectAsState()
    // 账号登录阶段。
    val loginPhase by viewModel.loginPhase.collectAsState()
    // 待完成的授权提示。
    val loginPrompt by viewModel.loginPrompt.collectAsState()
    // 账号状态说明。
    val loginMessage by viewModel.loginMessage.collectAsState()

    ProviderEditorScreen(
        uiState = uiState,
        draft = draft,
        isNew = viewModel.isNew,
        isSaving = saving,
        dirty = dirty,
        confirmation = confirmation,
        isTesting = operation == ProviderAction.Test,
        notice = notice,
        fieldErrors = fieldErrors,
        models = models,
        fetchingModels = operation == ProviderAction.Fetch,
        account = account,
        loginPhase = loginPhase,
        loginPrompt = loginPrompt,
        loginMessage = loginMessage,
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
        onSelectModel = viewModel::onSelectModel,
        onFetchModels = viewModel::onFetchModels,
        onContextWindowChange = viewModel::onContextWindowChange,
        onMaxOutputTokensChange = viewModel::onMaxOutputTokensChange,
        onSupportsVisionChange = viewModel::onSupportsVisionChange,
        onThinkingChange = viewModel::onThinkingChange,
        onReasoningEffortChange = viewModel::onReasoningEffortChange,
        onModelProtocolOverrideChange = viewModel::onModelProtocolOverrideChange,
        onModelBaseUrlOverrideChange = viewModel::onModelBaseUrlOverrideChange,
        onSystemPromptChange = viewModel::onSystemPromptChange,
        onTestConnection = viewModel::onTestConnection,
        onCancelAction = viewModel::cancelFormAction,
        onBackRequest = viewModel::requestBack,
        onResetRequest = viewModel::requestReset,
        onConfirmDiscard = viewModel::confirmDiscard,
        onConfirmReset = viewModel::confirmReset,
        onDismissConfirmation = viewModel::dismissConfirmation,
        onSave = { viewModel.saveForm()?.let { field -> providerEditorErrorIndex(viewModel.draft.value, field) } },
        onLogin = viewModel::onLogin,
        onCancelLogin = viewModel::onCancelLogin,
        onDisconnect = viewModel::onDisconnect,
        onOpenBrowser = viewModel::onOpenBrowser,
        onManageUsage = viewModel::onManageUsage,
    )
}

/**
 * 供应商表单页骨架。
 *
 * 负责页面阶段分支：加载中、配置已不存在与成功布局；成功布局交给
 * [providerEditorContent]。返回、重置和未保存确认由 ViewModel 状态驱动。
 *
 * @param uiState 页面阶段
 * @param draft 表单草稿
 * @param isNew 是否为新增模式
 * @param isSaving 保存是否进行中
 * @param isTesting 连接测试是否进行中
 * @param dirty 是否有未保存修改
 * @param confirmation 当前等待确认的重置或放弃操作
 * @param notice 表单内提示
 * @param fieldErrors 字段级校验错误
 * @param models 模型标识候选
 * @param fetchingModels 模型候选拉取是否进行中
 * @param account 订阅账号摘要
 * @param loginPhase 账号登录阶段
 * @param loginPrompt 待完成的授权提示
 * @param loginMessage 账号状态说明
 * @param onRetry 读取失败后的重试回调
 * @param onNameChange 名称变化回调
 * @param onProtocolChange 线协议变化回调
 * @param onAuthModeChange 认证方式变化回调
 * @param onBaseUrlChange 接口地址变化回调
 * @param onApiKeyChange API Key 变化回调
 * @param onAnthropicVersionChange Anthropic 版本变化回调
 * @param onWebSearchChange 托管联网搜索开关回调
 * @param onVertexProjectChange Vertex AI 项目标识变化回调
 * @param onVertexLocationChange Vertex AI 地域变化回调
 * @param onAddHeader 添加请求头回调
 * @param onRemoveHeader 删除请求头回调
 * @param onHeaderNameChange 请求头名称变化回调
 * @param onHeaderValueChange 请求头取值变化回调
 * @param onCustomBodyChange 自定义请求体变化回调
 * @param onFormatCustomBody 格式化自定义请求体回调
 * @param onSelectModel 模型选择回调
 * @param onFetchModels 拉取模型列表回调
 * @param onContextWindowChange 上下文窗口变化回调
 * @param onMaxOutputTokensChange 最大输出变化回调
 * @param onSupportsVisionChange 图片输入开关回调
 * @param onThinkingChange 思考开关回调
 * @param onReasoningEffortChange 思考强度回调
 * @param onModelProtocolOverrideChange 模型级协议覆写回调
 * @param onModelBaseUrlOverrideChange 模型级接口地址覆写回调
 * @param onSystemPromptChange 系统提示变化回调
 * @param onCancelAction 取消当前探测
 * @param onTestConnection 测试连接回调
 * @param onBackRequest 返回请求
 * @param onResetRequest 重置请求
 * @param onConfirmDiscard 确认放弃修改
 * @param onConfirmReset 确认重置表单
 * @param onDismissConfirmation 关闭确认框
 * @param onSave 保存并返回首个错误条目下标
 * @param onLogin 发起登录回调
 * @param onCancelLogin 取消登录回调
 * @param onDisconnect 断开登录回调
 * @param onOpenBrowser 打开浏览器授权回调
 * @param onManageUsage 管理订阅用量回调
 * @author Joker.X
 */
@Composable
internal fun ProviderEditorScreen(
    uiState: ProviderEditorUiState = ProviderEditorUiState.Loading,
    draft: ProviderConfigDraft = ProviderConfigDraft(),
    isNew: Boolean = true,
    isSaving: Boolean = false,
    isTesting: Boolean = false,
    dirty: Boolean = false,
    confirmation: FormConfirmation = FormConfirmation.None,
    notice: ProviderFormNotice? = null,
    fieldErrors: Map<ProviderEditorField, String> = emptyMap(),
    models: List<String> = emptyList(),
    fetchingModels: Boolean = false,
    account: ProviderAccountSummary? = null,
    loginPhase: ProviderLoginPhase = ProviderLoginPhase.IDLE,
    loginPrompt: ProviderLoginPrompt? = null,
    loginMessage: String? = null,
    initialHeadersExpanded: Boolean = false,
    initialBodyExpanded: Boolean = false,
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
    onSelectModel: (String) -> Unit = {},
    onFetchModels: () -> Unit = {},
    onContextWindowChange: (String) -> Unit = {},
    onMaxOutputTokensChange: (String) -> Unit = {},
    onSupportsVisionChange: (Boolean) -> Unit = {},
    onThinkingChange: (Boolean) -> Unit = {},
    onReasoningEffortChange: (ReasoningEffort) -> Unit = {},
    onModelProtocolOverrideChange: (String) -> Unit = {},
    onModelBaseUrlOverrideChange: (String) -> Unit = {},
    onSystemPromptChange: (String) -> Unit = {},
    onTestConnection: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    onBackRequest: () -> Unit = {},
    onResetRequest: () -> Unit = {},
    onConfirmDiscard: () -> Unit = {},
    onConfirmReset: () -> Unit = {},
    onDismissConfirmation: () -> Unit = {},
    onSave: () -> Int? = { null },
    onLogin: () -> Unit = {},
    onCancelLogin: () -> Unit = {},
    onDisconnect: () -> Unit = {},
    onOpenBrowser: () -> Unit = {},
    onManageUsage: () -> Unit = {},
) {
    val title = stringResource(
        if (isNew) {
            AiImplRes.string.ai_provider_form_new
        } else {
            AiImplRes.string.ai_provider_form_edit
        },
    )
    when (uiState) {
        ProviderEditorUiState.Loading -> AppScaffold(
            titleText = title,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) { PageLoading() }

        ProviderEditorUiState.Error -> AppScaffold(
            titleText = title,
            onBackClick = onBackRequest,
            contentShouldConsumePadding = true,
        ) {
            EmptyError(
                message = AiImplRes.string.ai_provider_load_failed,
                subtitle = null,
                onRetryClick = onRetry,
            )
        }

        ProviderEditorUiState.Success -> {
            // 请求头与请求体的展开状态属于页面局部交互，跨保存保留。
            var headersExpanded by remember { mutableStateOf(initialHeadersExpanded) }
            var bodyExpanded by remember { mutableStateOf(initialBodyExpanded) }
            // 首次报错时展开对应区域，保持错误与输入框同时可见。
            LaunchedEffect(fieldErrors.keys) {
                if (fieldErrors.keys.any { it is ProviderEditorField.Header }) headersExpanded = true
                if (ProviderEditorField.CustomBody in fieldErrors) bodyExpanded = true
            }
            AppFormScaffold(
                title = title,
                saving = isSaving,
                actionRunning = isTesting || fetchingModels || loginPhase != ProviderLoginPhase.IDLE,
                dirty = dirty,
                confirmation = confirmation,
                onBackRequest = onBackRequest,
                onSave = onSave,
                onResetRequest = onResetRequest,
                onConfirmDiscard = onConfirmDiscard,
                onConfirmReset = onConfirmReset,
                onDismissConfirmation = onDismissConfirmation,
            ) {
                providerEditorContent(
                draft = draft,
                isSaving = isSaving,
                isTesting = isTesting,
                notice = notice,
                fieldErrors = fieldErrors,
                models = models,
                fetchingModels = fetchingModels,
                account = account,
                loginPhase = loginPhase,
                loginPrompt = loginPrompt,
                loginMessage = loginMessage,
                headersExpanded = headersExpanded,
                onHeadersExpandedChange = { headersExpanded = it },
                bodyExpanded = bodyExpanded,
                onBodyExpandedChange = { bodyExpanded = it },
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
                onSelectModel = onSelectModel,
                onFetchModels = onFetchModels,
                onContextWindowChange = onContextWindowChange,
                onMaxOutputTokensChange = onMaxOutputTokensChange,
                onSupportsVisionChange = onSupportsVisionChange,
                onThinkingChange = onThinkingChange,
                onReasoningEffortChange = onReasoningEffortChange,
                onModelProtocolOverrideChange = onModelProtocolOverrideChange,
                onModelBaseUrlOverrideChange = onModelBaseUrlOverrideChange,
                onSystemPromptChange = onSystemPromptChange,
                onTestConnection = onTestConnection,
                onCancelAction = onCancelAction,
                onLogin = onLogin,
                onCancelLogin = onCancelLogin,
                onDisconnect = onDisconnect,
                onOpenBrowser = onOpenBrowser,
                onManageUsage = onManageUsage,
            )
            }
        }
    }
}

/**
 * 供应商表单页成功内容。
 *
 * 以列表条目承载全部字段，自上而下为连接配置、自定义请求头与请求体、模型配置、模型级覆盖与
 * 偏好策略。连接协议、认证方式、账号登录、Vertex AI、联网搜索与模型级覆盖都按当前连接与
 * 认证的真实能力显隐。
 *
 * @param draft 表单草稿
 * @param isSaving 保存是否进行中
 * @param isTesting 连接测试是否进行中
 * @param notice 表单内提示
 * @param fieldErrors 字段级校验错误
 * @param models 模型标识候选
 * @param fetchingModels 模型候选拉取是否进行中
 * @param account 订阅账号摘要
 * @param loginPhase 账号登录阶段
 * @param loginPrompt 待完成的授权提示
 * @param loginMessage 账号状态说明
 * @param headersExpanded 请求头区是否展开
 * @param onHeadersExpandedChange 请求头区展开变化回调
 * @param bodyExpanded 请求体区是否展开
 * @param onBodyExpandedChange 请求体区展开变化回调
 * @param onNameChange 名称变化回调
 * @param onProtocolChange 线协议变化回调
 * @param onAuthModeChange 认证方式变化回调
 * @param onBaseUrlChange 接口地址变化回调
 * @param onApiKeyChange API Key 变化回调
 * @param onAnthropicVersionChange Anthropic 版本变化回调
 * @param onWebSearchChange 托管联网搜索开关回调
 * @param onVertexProjectChange Vertex AI 项目标识变化回调
 * @param onVertexLocationChange Vertex AI 地域变化回调
 * @param onAddHeader 添加请求头回调
 * @param onRemoveHeader 删除请求头回调
 * @param onHeaderNameChange 请求头名称变化回调
 * @param onHeaderValueChange 请求头取值变化回调
 * @param onCustomBodyChange 自定义请求体变化回调
 * @param onFormatCustomBody 格式化自定义请求体回调
 * @param onSelectModel 模型选择回调
 * @param onFetchModels 拉取模型列表回调
 * @param onContextWindowChange 上下文窗口变化回调
 * @param onMaxOutputTokensChange 最大输出变化回调
 * @param onSupportsVisionChange 图片输入开关回调
 * @param onThinkingChange 思考开关回调
 * @param onReasoningEffortChange 思考强度回调
 * @param onModelProtocolOverrideChange 模型级协议覆写回调
 * @param onModelBaseUrlOverrideChange 模型级接口地址覆写回调
 * @param onSystemPromptChange 系统提示变化回调
 * @param onCancelAction 取消当前探测
 * @param onTestConnection 测试连接回调
 * @param onLogin 发起登录回调
 * @param onCancelLogin 取消登录回调
 * @param onDisconnect 断开登录回调
 * @param onOpenBrowser 打开浏览器授权回调
 * @param onManageUsage 管理订阅用量回调
 */
private fun LazyListScope.providerEditorContent(
    draft: ProviderConfigDraft,
    isSaving: Boolean,
    isTesting: Boolean,
    notice: ProviderFormNotice?,
    fieldErrors: Map<ProviderEditorField, String>,
    models: List<String>,
    fetchingModels: Boolean,
    account: ProviderAccountSummary?,
    loginPhase: ProviderLoginPhase,
    loginPrompt: ProviderLoginPrompt?,
    loginMessage: String?,
    headersExpanded: Boolean,
    onHeadersExpandedChange: (Boolean) -> Unit,
    bodyExpanded: Boolean,
    onBodyExpandedChange: (Boolean) -> Unit,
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
    onSelectModel: (String) -> Unit,
    onFetchModels: () -> Unit,
    onContextWindowChange: (String) -> Unit,
    onMaxOutputTokensChange: (String) -> Unit,
    onSupportsVisionChange: (Boolean) -> Unit,
    onThinkingChange: (Boolean) -> Unit,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onModelProtocolOverrideChange: (String) -> Unit,
    onModelBaseUrlOverrideChange: (String) -> Unit,
    onSystemPromptChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onCancelAction: () -> Unit,
    onLogin: () -> Unit,
    onCancelLogin: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenBrowser: () -> Unit,
    onManageUsage: () -> Unit,
) {
    val editable = !isSaving && !isTesting && !fetchingModels && loginPhase == ProviderLoginPhase.IDLE
    // 认证方式仅在服务商具备真实账号登录配置时展示，选项固定为 API Key 与对应订阅登录。
    val accountMode = draft.accountAuthMode?.takeIf { draft.accountLoginSupported }
        animatedPageItem("provider-connection") {
            SectionHeading(
                titleResId = AiImplRes.string.ai_provider_section_connection,
                topSpacing = 0.dp,
            )
        }
        if (!draft.isOAuth) {
        animatedPageItem("provider-protocol") {
            // 接口格式是连接配置区的首要选项，决定请求编解码实现与后续字段的显隐。
            val protocols = draft.allowedProtocols
            val protocolIndex = protocols.indexOf(draft.protocol).coerceAtLeast(0)
            val protocolLabels = protocols.map { apiProtocolLabel(it) }
            AppCard {
                AppDropdownPreference(
                        title = stringResource(AiImplRes.string.ai_provider_format),
                        items = protocolLabels,
                        selectedIndex = protocolIndex,
                    onSelectedIndexChange = { index ->
                        protocols.getOrNull(index)?.let(onProtocolChange)
                    },
                    enabled = editable,
                )
            }
        }
        }
        animatedPageItem("provider-name") {
            // 配置名称：列表与输入栏模型标签都读取该名称。
            AppInputView(
                value = draft.providerName,
                required = true,
                onValueChange = onNameChange,
                title = stringResource(AiImplRes.string.ai_provider_name),
                showClearButton = true,
                errorMessage = fieldErrors[ProviderEditorField.Name].orEmpty(),
                enabled = editable,
            )
        }
        if (accountMode != null) {
            animatedPageItem("provider-auth") {
                val authModes = listOf(ProviderAuthModes.API_KEY) + listOfNotNull(accountMode)
                val authLabels = listOf(
                    stringResource(AiImplRes.string.ai_provider_auth_api_key),
                    stringResource(AiImplRes.string.ai_provider_auth_account),
                )
                AppCard {
                    AppDropdownPreference(
                        title = stringResource(AiImplRes.string.ai_provider_auth_method),
                        items = authLabels,
                        selectedIndex = if (draft.isOAuth) 1 else 0,
                        onSelectedIndexChange = { index ->
                            authModes.getOrNull(index)?.let(onAuthModeChange)
                        },
                        enabled = editable,
                    )
                }
            }
        }
        if (draft.isOAuth && !draft.accountLoginSupported) {
            animatedPageItem("provider-unsupported") {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_login_unavailable),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        } else if (draft.isOAuth) {
            animatedPageItem("provider-account") {
                ProviderAccountSummaryCard(
                    enabled = !isSaving && !isTesting && !fetchingModels,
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
            animatedPageItem("provider-endpoint") {
                // 接口地址：预置服务商已自动预填官方地址，自定义配置由用户填写。
                AppInputView(
                    value = draft.baseUrl,
                    required = draft.baseUrlRequired,
                    onValueChange = onBaseUrlChange,
                    title = stringResource(AiImplRes.string.ai_provider_base_url),
                    label = stringResource(AiImplRes.string.ai_provider_base_url_example, draft.protocol.placeholderBaseUrl),
                    showClearButton = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    errorMessage = fieldErrors[ProviderEditorField.BaseUrl].orEmpty(),
                    enabled = editable,
                )
            }
            draft.endpointPreview?.let { preview ->
                animatedPageItem("provider-endpoint-hint") {
                    AppText(
                        text = stringResource(AiImplRes.string.ai_provider_endpoint_preview, preview),
                        level = AppTextLevel.CAPTION,
                        color = AppColors.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                    )
                }
            }
            animatedPageItem("provider-key") {
                // API Key 的明文查看由输入卡片自带的密码显隐负责。
                AppInputView(
                    value = draft.apiKey,
                    required = draft.apiKeyRequired,
                    onValueChange = onApiKeyChange,
                    title = stringResource(AiImplRes.string.ai_provider_api_key),
                    showClearButton = true,
                    showPasswordToggle = true,
                    initialPasswordVisible = false,
                    errorMessage = fieldErrors[ProviderEditorField.ApiKey].orEmpty(),
                    enabled = editable,
                )
            }
            if (draft.supportsVertexConfig) {
                animatedPageItem("provider-project") {
                    AppInputView(
                        value = draft.vertexProject,
                        required = draft.projectRequired,
                        onValueChange = onVertexProjectChange,
                        title = stringResource(AiImplRes.string.ai_provider_vertex_project),
                        showClearButton = true,
                        enabled = editable,
                    )
                }
                animatedPageItem("provider-location") {
                    AppInputView(
                        value = draft.vertexLocation,
                        onValueChange = onVertexLocationChange,
                        title = stringResource(AiImplRes.string.ai_provider_vertex_location),
                        showClearButton = true,
                        enabled = editable,
                    )
                }
                animatedPageItem("provider-vertex-hint") {
                    AppText(
                        text = if (fieldErrors[ProviderEditorField.Vertex].isNullOrBlank()) {
                            stringResource(AiImplRes.string.ai_provider_vertex_hint)
                        } else {
                            fieldErrors[ProviderEditorField.Vertex].orEmpty()
                        },
                        level = AppTextLevel.CAPTION,
                        color = if (fieldErrors[ProviderEditorField.Vertex].isNullOrBlank()) AppColors.onSurfaceVariantSummary else AppColors.error,
                        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                    )
                }
            }
            if (draft.supportsAnthropicVersion) {
                animatedPageItem("provider-anthropic") {
                    // Anthropic 协议版本作为请求头发送，Messages 协议下可单独调整。
                    AppInputView(
                        value = draft.anthropicVersion,
                        onValueChange = onAnthropicVersionChange,
                        title = stringResource(AiImplRes.string.ai_provider_anthropic_version),
                        showClearButton = true,
                        enabled = editable,
                    )
                }
            }
            if (draft.supportsHostedWebSearch) {
                animatedPageItem("provider-search") {
                    // 托管联网搜索按当前协议能力展示，不支持该能力的协议不保留隐藏取值。
                    AppCard {
                        AppSwitchPreference(
                            title = stringResource(
                                if (draft.protocol.isGemini) AiImplRes.string.ai_provider_google_search else AiImplRes.string.ai_provider_web_search,
                            ),
                            checked = draft.hostedWebSearchEnabled,
                            onCheckedChange = onWebSearchChange,
                            enabled = editable,
                        )
                    }
                }
            }
        }
        animatedPageItem("provider-test") {
            AppFormAsyncAction(
                title = stringResource(AiImplRes.string.ai_provider_test),
                status = if (isTesting) stringResource(AiImplRes.string.ai_provider_testing) else "",
                running = isTesting,
                enabled = editable,
                onStart = onTestConnection,
                onCancel = onCancelAction,
            )
        }
        animatedPageItem("provider-headers-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_headers)
        }
        animatedPageItem("provider-headers") {
            ProviderHeadersSection(
                headers = draft.headerRows,
                enabled = editable,
                expanded = headersExpanded,
                onExpandedChange = onHeadersExpandedChange,
                onAdd = onAddHeader,
                onRemove = onRemoveHeader,
                onNameChange = onHeaderNameChange,
                onValueChange = onHeaderValueChange,
                headerError = { id, isValue -> fieldErrors[ProviderEditorField.Header(id, isValue)].orEmpty() },
            )
        }
        animatedPageItem("provider-body") {
            ProviderCustomBodySection(
                customBodyJson = draft.customBodyJson,
                enabled = editable,
                errorMessage = fieldErrors[ProviderEditorField.CustomBody],
                expanded = bodyExpanded,
                onExpandedChange = onBodyExpandedChange,
                onValueChange = onCustomBodyChange,
                onFormat = onFormatCustomBody,
            )
        }
        animatedPageItem("provider-model-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_model)
        }
        animatedPageItem("provider-model") {
            // 模型标识：点击行拉取或展开模型列表选择，列表不可用时手动输入兜底。
            AppExpandableGroupContent(expanded = fetchingModels) {
                AppFormAsyncAction(
                    title = stringResource(AiImplRes.string.ai_provider_model_fetch),
                    status = stringResource(AiImplRes.string.ai_provider_model_fetching),
                    running = true,
                    enabled = false,
                    onStart = onFetchModels,
                    onCancel = onCancelAction,
                )
            }
            AppExpandableGroupContent(expanded = !fetchingModels) {
                ProviderModelField(
                    value = draft.model,
                    required = draft.modelRequired,
                    enabled = editable,
                    models = models,
                    fetching = fetchingModels,
                    onModelChange = onSelectModel,
                    onFetchModels = onFetchModels,
                )
            }
            fieldErrors[ProviderEditorField.Model]?.let { message ->
                AppText(
                    text = message,
                    level = AppTextLevel.CAPTION,
                    color = AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        animatedPageItem("provider-context") {
            // 上下文窗口按 Token 计，留空表示沿用模型元数据。
            AppInputView(
                value = draft.contextWindow,
                onValueChange = onContextWindowChange,
                title = stringResource(AiImplRes.string.ai_provider_context_window),
                label = stringResource(AiImplRes.string.ai_provider_context_window_hint),
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                errorMessage = fieldErrors[ProviderEditorField.ContextWindow].orEmpty(),
                enabled = editable,
            )
        }
        animatedPageItem("provider-output") {
            // 最大输出按 Token 计，留空表示沿用模型元数据。
            AppInputView(
                value = draft.maxOutputTokens,
                onValueChange = onMaxOutputTokensChange,
                title = stringResource(AiImplRes.string.ai_provider_max_output),
                label = stringResource(AiImplRes.string.ai_provider_max_output_hint),
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                errorMessage = fieldErrors[ProviderEditorField.MaxOutputTokens].orEmpty(),
                enabled = editable,
            )
        }
        animatedPageItem("provider-images") {
            // 图片能力默认开启；关闭后请求与观察都不再携带图片。
            AppCard {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_provider_support_vision),
                    summary = stringResource(AiImplRes.string.ai_provider_support_vision_summary),
                    checked = draft.supportsVision,
                    onCheckedChange = onSupportsVisionChange,
                    enabled = editable,
                )
            }
        }
        animatedPageItem("provider-thinking") {
            // 思考开关与强度受当前模型能力约束：强制思考的模型不能关闭开关。
            val reasoningOptions = draft.selectableReasoningEfforts
            val effortLabels = reasoningOptions.map { effort -> reasoningEffortLabel(effort) }
            val effortIndex = reasoningOptions.indexOf(draft.reasoningEffort).coerceAtLeast(0)
            AppCard {
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_provider_thinking),
                            summary = if (draft.thinkingLocked) {
                                stringResource(AiImplRes.string.ai_provider_thinking_mandatory)
                            } else {
                                null
                            },
                            checked = draft.thinkingLocked || draft.thinkingEnabled,
                            onCheckedChange = onThinkingChange,
                            enabled = !draft.thinkingLocked && editable,
                        )
                    }
                    item {
                        AppDropdownPreference(
                            title = stringResource(AiImplRes.string.ai_provider_effort),
                            items = effortLabels,
                            selectedIndex = effortIndex,
                            enabled = (draft.thinkingEnabled || draft.thinkingLocked) && editable,
                            onSelectedIndexChange = { index ->
                                reasoningOptions.getOrNull(index)?.let(onReasoningEffortChange)
                            },
                        )
                    }
                }
            }
        }
        if (draft.supportsModelProtocolOverride) {
            animatedPageItem("provider-override-heading") {
                SectionHeading(titleResId = AiImplRes.string.ai_provider_section_model_override)
            }
            animatedPageItem("provider-override") {
                val modelProtocolValues = listOf("") + ApiProtocol.MODEL_OVERRIDABLE.map { it.wireId }
                val modelProtocolLabels = listOf(stringResource(AiImplRes.string.ai_provider_model_protocol_inherit)) +
                    ApiProtocol.MODEL_OVERRIDABLE.map { apiProtocolLabel(it) }
                val modelProtocolIndex = modelProtocolValues.indexOf(draft.modelProtocolOverride).coerceAtLeast(0)
                AppCard {
                    AppDropdownPreference(
                        title = stringResource(AiImplRes.string.ai_provider_model_protocol_override),
                        items = modelProtocolLabels,
                        selectedIndex = modelProtocolIndex,
                        onSelectedIndexChange = { index ->
                            modelProtocolValues.getOrNull(index)?.let(onModelProtocolOverrideChange)
                        },
                        enabled = editable,
                    )
                }
            }
            animatedPageItem("provider-override-url") {
                AppInputView(
                    value = draft.modelBaseUrlOverride,
                    onValueChange = onModelBaseUrlOverrideChange,
                    title = stringResource(AiImplRes.string.ai_provider_model_base_url_override),
                    label = stringResource(AiImplRes.string.ai_provider_model_base_url_hint),
                    showClearButton = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    errorMessage = fieldErrors[ProviderEditorField.ModelBaseUrlOverride].orEmpty(),
                    enabled = editable,
                )
            }
        }
        animatedPageItem("provider-policy-heading") {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_policy)
        }
        animatedPageItem("provider-policy") {
            // 系统提示留空时使用 Agent 层默认提示，多行卡片固定高度并随列表滚动。
            AppInputView(
                value = draft.systemPrompt,
                onValueChange = onSystemPromptChange,
                title = stringResource(AiImplRes.string.ai_provider_system_prompt),
                label = stringResource(AiImplRes.string.ai_provider_system_prompt_hint),
                singleLine = false,
                enabled = editable,
            )
        }
        if (notice != null) {
            animatedPageItem("provider-notice") {
                // 表单内提示：成功使用主色，失败使用错误色。
                AppText(
                    text = notice.message,
                    level = AppTextLevel.SECONDARY,
                    color = if (notice.success) AppColors.primary else AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
}

/**
 * 将字段校验错误映射到表单正文条目下标。
 * @param draft 当前草稿，用于还原条件字段的显示顺序
 * @param field 首个错误字段
 * @return 正文条目下标，供 AppFormScaffold 滚动定位
 */
internal fun providerEditorErrorIndex(draft: ProviderConfigDraft, field: ProviderEditorField): Int {
    var index = 0
    // 连接配置标题。
    index++
    if (!draft.isOAuth) index++
    if (field == ProviderEditorField.Name) return index
    index++
    if (draft.accountAuthMode?.takeIf { draft.accountLoginSupported } != null) index++
    if (draft.isOAuth && !draft.accountLoginSupported) {
        index++
    } else if (draft.isOAuth) {
        index++
    } else {
        if (field == ProviderEditorField.BaseUrl) return index
        index++
        if (draft.endpointPreview != null) index++
        if (field == ProviderEditorField.ApiKey) return index
        index++
        if (draft.supportsVertexConfig) {
            if (field == ProviderEditorField.Vertex) return index
            index += 3
        }
        if (draft.supportsAnthropicVersion) index++
        if (draft.supportsHostedWebSearch) index++
    }
    // 测试连接。
    index++
    // 请求头标题与编辑区。
    index++
    if (field is ProviderEditorField.Header) return index
    index++
    if (field == ProviderEditorField.CustomBody) return index
    index++
    // 模型标题与模型选择。
    index++
    if (field == ProviderEditorField.Model) return index
    index++
    if (field == ProviderEditorField.ContextWindow) return index
    index++
    if (field == ProviderEditorField.MaxOutputTokens) return index
    index++
    // 图片识别与思考配置。
    index++
    index++
    if (draft.supportsModelProtocolOverride) {
        index++
        index++
        if (field == ProviderEditorField.ModelBaseUrlOverride) return index
        index++
    }
    // 偏好与策略标题、系统提示。
    index++
    index++
    return index
}

/**
 * 订阅账号摘要卡片。
 *
 * 采用设置页的卡片分组样式展示账号名称、登录状态与说明；等待浏览器授权时展示授权码与操作入口，
 * 已登录时可管理用量或退出，未登录、登录失效与订阅不可用使用不同状态文案。
 *
 * @param enabled 是否允许操作订阅账号
 * @param draft 当前草稿
 * @param account 账号摘要
 * @param loginPhase 登录阶段
 * @param loginPrompt 待完成授权提示
 * @param message 账号状态说明
 * @param onOpenBrowser 打开浏览器回调
 * @param onManageUsage 管理用量回调
 * @param onLogin 发起登录回调
 * @param onCancelLogin 取消登录回调
 * @param onDisconnect 断开登录回调
 */
@Composable
private fun ProviderAccountSummaryCard(
    enabled: Boolean,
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
    val brandTitle = account?.email ?: account?.displayName ?: stringResource(
        if (grok) AiImplRes.string.ai_provider_account_grok else AiImplRes.string.ai_provider_account_codex,
    )
    val status = when (loginPhase) {
        ProviderLoginPhase.SAVING -> stringResource(AiImplRes.string.ai_provider_login_saving)
        ProviderLoginPhase.AUTHORIZING -> stringResource(
            if (loginPrompt == null) AiImplRes.string.ai_provider_login_preparing else AiImplRes.string.ai_provider_login_waiting,
        )
        ProviderLoginPhase.SYNCING -> stringResource(AiImplRes.string.ai_provider_login_syncing)
        ProviderLoginPhase.DISCONNECTING -> stringResource(AiImplRes.string.ai_provider_login_logging_out)
        ProviderLoginPhase.IDLE -> when {
            account == null -> stringResource(AiImplRes.string.ai_provider_login_status_signed_out)
            account.needsReauthentication -> stringResource(AiImplRes.string.ai_provider_login_status_expired)
            !account.planEnabled -> stringResource(AiImplRes.string.ai_provider_login_status_unavailable)
            else -> stringResource(AiImplRes.string.ai_provider_logged_in)
        }
    }
    val detail = message ?: when (loginPhase) {
        ProviderLoginPhase.SAVING, ProviderLoginPhase.AUTHORIZING, ProviderLoginPhase.SYNCING, ProviderLoginPhase.DISCONNECTING -> null
        ProviderLoginPhase.IDLE -> when {
            account == null -> stringResource(if (grok) AiImplRes.string.ai_provider_login_hint_grok else AiImplRes.string.ai_provider_login_hint_codex)
            account.needsReauthentication -> stringResource(AiImplRes.string.ai_provider_login_reauth)
            !account.planEnabled -> stringResource(AiImplRes.string.ai_provider_login_plan_disabled)
            else -> null
        }
    }
    val busy = loginPhase != ProviderLoginPhase.IDLE
    val prompt = loginPrompt
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item {
                AppBasicComponent(title = brandTitle, summary = status)
            }
            animatedFormItem("account-detail", detail != null) {
                AppText(
                    text = detail.orEmpty(),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
            animatedFormItem("auth-code", loginPhase == ProviderLoginPhase.AUTHORIZING && prompt?.userCode != null) {
                AppBasicComponent {
                    AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                        AppText(
                            text = stringResource(AiImplRes.string.ai_provider_auth_code),
                            level = AppTextLevel.CAPTION,
                            color = AppColors.onSurfaceVariantSummary,
                        )
                        AppText(
                            text = prompt?.userCode.orEmpty(),
                            level = AppTextLevel.TITLE,
                            color = AppColors.onSurface,
                        )
                    }
                }
            }
            animatedFormItem("auth-prompt", loginPhase == ProviderLoginPhase.AUTHORIZING && prompt != null) {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_login_prompt),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
            animatedFormItem("auth-hint", loginPhase == ProviderLoginPhase.AUTHORIZING && prompt?.userCode != null) {
                AppText(
                    text = stringResource(AiImplRes.string.ai_provider_auth_code_hint),
                    level = AppTextLevel.CAPTION,
                    color = AppColors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall),
                )
            }
            item {
                AppRow(modifier = Modifier.fillMaxWidth().padding(horizontal = SpaceHorizontalMedium, vertical = SpaceVerticalSmall)) {
                    if (busy) {
                        if (loginPrompt != null) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_provider_open_browser),
                                enabled = enabled,
                                onClick = onOpenBrowser,
                                tone = AppTextButtonTone.PRIMARY,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (loginPhase in setOf(ProviderLoginPhase.SAVING, ProviderLoginPhase.AUTHORIZING, ProviderLoginPhase.SYNCING)) {
                            AppTextButton(
                                text = stringResource(AiRes.string.ai_action_cancel),
                                enabled = enabled,
                                onClick = onCancelLogin,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    } else {
                        if (needsLogin) {
                            AppTextButton(
                                text = stringResource(if (loggedIn) AiImplRes.string.ai_provider_reauthorize else if (grok) AiImplRes.string.ai_provider_auth_grok else AiImplRes.string.ai_provider_auth_codex),
                                enabled = enabled,
                                onClick = onLogin,
                                tone = AppTextButtonTone.PRIMARY,
                                modifier = Modifier.weight(1f),
                            )
                        } else if (!grok) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_provider_manage_usage),
                                enabled = enabled,
                                onClick = onManageUsage,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (loggedIn) {
                            AppTextButton(
                                text = stringResource(AiImplRes.string.ai_provider_sign_out),
                                enabled = enabled,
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
 * 思考强度的展示文案。
 *
 * 关闭、默认与全部强度均使用本地化文案，避免同一表单混杂未翻译的英文选项。
 *
 * @param effort 思考强度
 * @return 展示文案
 */
@Composable
private fun reasoningEffortLabel(effort: ReasoningEffort): String = stringResource(
    when (effort) {
        ReasoningEffort.OFF -> AiImplRes.string.ai_provider_effort_off
        ReasoningEffort.DEFAULT -> AiImplRes.string.ai_provider_effort_default
        ReasoningEffort.MINIMAL -> AiImplRes.string.ai_provider_effort_minimal
        ReasoningEffort.LOW -> AiImplRes.string.ai_provider_effort_low
        ReasoningEffort.MEDIUM -> AiImplRes.string.ai_provider_effort_medium
        ReasoningEffort.HIGH -> AiImplRes.string.ai_provider_effort_high
        ReasoningEffort.XHIGH -> AiImplRes.string.ai_provider_effort_xhigh
        ReasoningEffort.MAX -> AiImplRes.string.ai_provider_effort_max
    },
)

/**
 * 线协议展示文案。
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

/**
 * 预览用 OpenAI Responses 连接，带模型级参数与思考能力。
 *
 * @return 表单草稿
 */
internal fun openAiKeyDraft(): ProviderConfigDraft = ProviderConfigDraft(
    configId = "preview-openai",
    providerId = "builtin-openai",
    providerName = "OpenAI",
    providerType = ProviderTypes.OPENAI_COMPATIBLE,
    providerSourceType = ProviderSourceTypes.OPENAI,
    protocol = ApiProtocol.OPENAI_RESPONSES,
    baseUrl = "https://api.openai.com/v1",
    apiKey = "sk-preview-secret",
    modelKey = "preview-model",
    model = "gpt-5.5",
    contextWindow = "400000",
    maxOutputTokens = "128000",
    thinkingEnabled = true,
    reasoningEffort = ReasoningEffort.HIGH,
    reasoningCapabilities = ModelReasoningCapabilities(
        supportedEfforts = listOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
        defaultEffort = ReasoningEffort.MEDIUM,
        canDisable = true,
    ),
)

/**
 * 预览用自定义网关连接，展示模型级协议与接口地址覆写。
 *
 * @return 表单草稿
 */
internal fun customGatewayDraft(): ProviderConfigDraft = ProviderConfigDraft(
    configId = "preview-gateway",
    providerName = "Custom gateway",
    providerType = ProviderTypes.OPENAI_COMPATIBLE,
    providerSourceType = ProviderSourceTypes.CUSTOM,
    protocol = ApiProtocol.OPENAI_RESPONSES,
    baseUrl = "https://llm.example.com/v1",
    apiKey = "sk-preview-gateway",
    modelKey = "preview-gateway-model",
    model = "claude-gateway",
    modelProtocolOverride = ApiProtocol.ANTHROPIC_MESSAGES.wireId,
    modelBaseUrlOverride = "https://llm.example.com/anthropic",
)

/**
 * 账号未登录或等待授权码的预览草稿。
 *
 * @param mode 订阅认证方式
 * @return 表单草稿
 */
internal fun accountLoginDraft(mode: String): ProviderConfigDraft = ProviderConfigDraft(
    providerId = if (mode == ProviderAuthModes.XAI_GROK) "builtin-xai" else "builtin-openai",
    providerName = if (mode == ProviderAuthModes.XAI_GROK) "xAI" else "OpenAI",
    modelKey = "",
    model = "",
).withAuthMode(mode)

/** 原编辑页浅色预览：现有 API Key 连接与模型级参数。 */
@ScreenPreview
@Composable
private fun ProviderEditorScreenPreview() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = openAiKeyDraft(),
            isNew = false,
            models = listOf("gpt-5.5", "gpt-5.6", "gpt-6.1-sol"),
        )
    }
}

/** 原编辑页深色预览：现有 API Key 连接与模型级参数。 */
@ScreenPreviewDark
@Composable
private fun ProviderEditorScreenPreviewDark() {
    AppTheme(darkTheme = true) {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = openAiKeyDraft(),
            isNew = false,
            models = listOf("gpt-5.5", "gpt-5.6", "gpt-6.1-sol"),
        )
    }
}

/** 模型与模型级覆盖区高视口预览，一次展开下方分组以检查字段完整性。 */
@Preview(name = "Tall (model settings)", widthDp = 390, heightDp = 2700, showBackground = true)
@Composable
private fun ProviderEditorModelOverridesPreview() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = customGatewayDraft(),
            isNew = false,
            models = listOf("claude-gateway"),
        )
    }
}

/** 订阅账号等待浏览器授权与设备码的浅色预览。 */
@ScreenPreview
@Composable
private fun ProviderEditorAccountWaitingPreview() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = accountLoginDraft(ProviderAuthModes.XAI_GROK),
            loginPhase = ProviderLoginPhase.AUTHORIZING,
            loginPrompt = ProviderLoginPrompt("https://accounts.x.ai/device", userCode = "ABCD-1234"),
        )
    }
}

/** 订阅账号等待浏览器授权与设备码的深色预览。 */
@ScreenPreviewDark
@Composable
private fun ProviderEditorAccountWaitingPreviewDark() {
    AppTheme(darkTheme = true) {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = accountLoginDraft(ProviderAuthModes.XAI_GROK),
            loginPhase = ProviderLoginPhase.AUTHORIZING,
            loginPrompt = ProviderLoginPrompt("https://accounts.x.ai/device", userCode = "ABCD-1234"),
        )
    }
}

/** 中文编辑页浅色预览，检查字段标签、值、按钮与说明均为中文。 */
@Preview(name = "Phone (zh-CN)", showBackground = true, device = Devices.PHONE, locale = "zh-rCN")
@Composable
private fun ProviderEditorScreenPreviewZh() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = openAiKeyDraft(),
            isNew = false,
            models = listOf("gpt-5.5", "gpt-5.6", "gpt-6.1-sol"),
        )
    }
}

/** 中文账号等待授权浅色预览，检查登录卡片文案与状态。 */
@Preview(name = "Phone (zh-CN)", showBackground = true, device = Devices.PHONE, locale = "zh-rCN")
@Composable
private fun ProviderEditorAccountWaitingPreviewZh() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = accountLoginDraft(ProviderAuthModes.XAI_GROK),
            loginPhase = ProviderLoginPhase.AUTHORIZING,
            loginPrompt = ProviderLoginPrompt("https://accounts.x.ai/device", userCode = "ABCD-1234"),
        )
    }
}

/** 拉取候选模型期间保留取消或停止入口，其余控件锁定。 */
@Preview(name = "拉取候选模型", locale = "zh-rCN", widthDp = 390, heightDp = 1900)
@Composable
private fun ProviderFetchPreview() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = openAiKeyDraft(),
            isNew = false,
            fetchingModels = true,
        )
    }
}

/** 连接测试期间保留取消或停止入口，其余控件锁定。 */
@Preview(name = "连接测试", locale = "zh-rCN", widthDp = 390, heightDp = 1900)
@Composable
private fun ProviderProbePreview() {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = openAiKeyDraft(),
            isNew = false,
            isTesting = true,
        )
    }
}
