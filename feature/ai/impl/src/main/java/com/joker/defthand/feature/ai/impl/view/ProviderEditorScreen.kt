package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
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
import com.joker.defthand.core.designsystem.annotation.ScreenPreview
import com.joker.defthand.core.designsystem.annotation.ScreenPreviewDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalXLarge
import com.joker.defthand.core.navigation.navigateBack
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.adaptive.bp
import com.joker.defthand.core.ui.component.empty.EmptyError
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.loading.PageLoading
import com.joker.defthand.core.ui.component.preference.AppSwitchPreference
import com.joker.defthand.core.ui.component.scaffold.AppScaffold
import com.joker.defthand.core.ui.component.scaffold.MiuixPageLazyColumn
import com.joker.defthand.core.ui.component.section.SectionHeading
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.OpenAiEndpointMode
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.api.model.agent.ProviderTypes
import com.joker.defthand.feature.ai.api.model.agent.ReasoningEffort
import com.joker.defthand.feature.ai.api.navigation.AiRoutes
import com.joker.defthand.feature.ai.impl.component.ProviderHeadersSection
import com.joker.defthand.feature.ai.impl.component.ProviderModelField
import com.joker.defthand.feature.ai.impl.state.ProviderEditorUiState
import com.joker.defthand.feature.ai.impl.model.ProviderConfigDraft
import com.joker.defthand.feature.ai.impl.viewmodel.ProviderEditorViewModel
import com.joker.defthand.feature.ai.impl.model.ProviderFormNotice
import io.github.suqi8.coui.kmp.preference.WindowDropdownPreference
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.component.providerName
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 供应商表单页路由入口。
 *
 * 页面自行托管 [ProviderEditorViewModel]，按导航参数加载草稿后逐项收集页面阶段与业务状态，
 * 再把事件回传到 ViewModel；保存成功后由 ViewModel 关闭页面，列表经仓库状态流刷新。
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
    // 表单草稿：连接、模型、请求头与偏好策略的全部输入。
    val draft by viewModel.draft.collectAsState()
    // 保存是否进行中。
    val isSaving by viewModel.isSaving.collectAsState()
    // 连接测试是否进行中。
    val isTesting by viewModel.isTesting.collectAsState()
    // 表单内提示：校验失败原因或连接测试结果。
    val notice by viewModel.notice.collectAsState()
    // 已拉取的模型标识列表，供模型名下拉选择。
    val models by viewModel.models.collectAsState()
    // 模型列表是否正在拉取。
    val fetchingModels by viewModel.isFetchingModels.collectAsState()

    ProviderEditorScreen(
        uiState = uiState,
        draft = draft,
        isNew = viewModel.isNew,
        isSaving = isSaving,
        isTesting = isTesting,
        notice = notice,
        models = models,
        fetchingModels = fetchingModels,
        onRetry = viewModel::onRetry,
        onNameChange = viewModel::onNameChange,
        onFormatChange = viewModel::onFormatChange,
        onBaseUrlChange = viewModel::onBaseUrlChange,
        onApiKeyChange = viewModel::onApiKeyChange,
        onEndpointModeChange = viewModel::onEndpointModeChange,
        onAnthropicVersionChange = viewModel::onAnthropicVersionChange,
        onWebSearchChange = viewModel::onWebSearchChange,
        onAddHeader = viewModel::onAddHeader,
        onRemoveHeader = viewModel::onRemoveHeader,
        onHeaderNameChange = viewModel::onHeaderNameChange,
        onHeaderValueChange = viewModel::onHeaderValueChange,
        onModelChange = viewModel::onModelChange,
        onSelectModel = viewModel::onSelectModel,
        onFetchModels = viewModel::onFetchModels,
        onContextWindowChange = viewModel::onContextWindowChange,
        onSupportsVisionChange = viewModel::onSupportsVisionChange,
        onThinkingChange = viewModel::onThinkingChange,
        onReasoningEffortChange = viewModel::onReasoningEffortChange,
        onEnabledChange = viewModel::onEnabledChange,
        onSystemPromptChange = viewModel::onSystemPromptChange,
        onTestConnection = viewModel::onTestConnection,
        onSave = viewModel::onSave,
    )
}

/**
 * 供应商表单页骨架。
 *
 * 负责页面框架与阶段分支：加载中、配置已不存在与成功布局；成功布局交给
 * [ProviderEditorContent]。
 *
 * @param uiState 页面阶段
 * @param draft 表单草稿
 * @param isNew 是否为新增模式
 * @param isSaving 保存是否进行中
 * @param isTesting 连接测试是否进行中
 * @param notice 表单内提示
 * @param onRetry 读取失败后的重试回调
 * @param onNameChange 名称变化回调
 * @param onFormatChange 接口格式变化回调
 * @param onBaseUrlChange 接口地址变化回调
 * @param onApiKeyChange API Key 变化回调
 * @param onEndpointModeChange 端点形态变化回调
 * @param onAnthropicVersionChange Anthropic 版本变化回调
 * @param onWebSearchChange 联网搜索开关回调
 * @param onAddHeader 添加请求头回调
 * @param onRemoveHeader 删除请求头回调
 * @param onHeaderNameChange 请求头名称变化回调
 * @param onHeaderValueChange 请求头取值变化回调
 * @param onModelChange 模型名变化回调
 * @param onContextWindowChange 上下文窗口变化回调
 * @param onThinkingChange 思考开关变化回调
 * @param onReasoningEffortChange 思考强度变化回调
 * @param onEnabledChange 启用开关回调
 * @param onSystemPromptChange 系统提示变化回调
 * @param onTestConnection 测试连接回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
internal fun ProviderEditorScreen(
    uiState: ProviderEditorUiState = ProviderEditorUiState.Loading,
    draft: ProviderConfigDraft = ProviderConfigDraft(),
    isNew: Boolean = true,
    isSaving: Boolean = false,
    isTesting: Boolean = false,
    notice: ProviderFormNotice? = null,
    models: List<String> = emptyList(),
    fetchingModels: Boolean = false,
    onRetry: () -> Unit = {},
    onNameChange: (String) -> Unit = {},
    onFormatChange: (String) -> Unit = {},
    onBaseUrlChange: (String) -> Unit = {},
    onApiKeyChange: (String) -> Unit = {},
    onEndpointModeChange: (String) -> Unit = {},
    onAnthropicVersionChange: (String) -> Unit = {},
    onWebSearchChange: (Boolean) -> Unit = {},
    onAddHeader: () -> Unit = {},
    onRemoveHeader: (Int) -> Unit = {},
    onHeaderNameChange: (Int, String) -> Unit = { _, _ -> },
    onHeaderValueChange: (Int, String) -> Unit = { _, _ -> },
    onModelChange: (String) -> Unit = {},
    onSelectModel: (String) -> Unit = {},
    onFetchModels: () -> Unit = {},
    onContextWindowChange: (String) -> Unit = {},
    onSupportsVisionChange: (Boolean) -> Unit = {},
    onThinkingChange: (Boolean) -> Unit = {},
    onReasoningEffortChange: (ReasoningEffort) -> Unit = {},
    onEnabledChange: (Boolean) -> Unit = {},
    onSystemPromptChange: (String) -> Unit = {},
    onTestConnection: () -> Unit = {},
    onSave: () -> Unit = {},
) {
    AppScaffold(
        titleText = stringResource(
            if (isNew) {
                AiImplRes.string.ai_provider_form_new
            } else {
                AiImplRes.string.ai_provider_form_edit
            },
        ),
        onBackClick = { navigateBack() },
        // 表单列表自行消费 Scaffold 内边距，大标题随列表滚动折叠。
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
                models = models,
                fetchingModels = fetchingModels,
                onNameChange = onNameChange,
                onFormatChange = onFormatChange,
                onBaseUrlChange = onBaseUrlChange,
                onApiKeyChange = onApiKeyChange,
                onEndpointModeChange = onEndpointModeChange,
                onAnthropicVersionChange = onAnthropicVersionChange,
                onWebSearchChange = onWebSearchChange,
                onAddHeader = onAddHeader,
                onRemoveHeader = onRemoveHeader,
                onHeaderNameChange = onHeaderNameChange,
                onHeaderValueChange = onHeaderValueChange,
                onModelChange = onModelChange,
                onSelectModel = onSelectModel,
                onFetchModels = onFetchModels,
                onContextWindowChange = onContextWindowChange,
                onSupportsVisionChange = onSupportsVisionChange,
                onThinkingChange = onThinkingChange,
                onReasoningEffortChange = onReasoningEffortChange,
                onEnabledChange = onEnabledChange,
                onSystemPromptChange = onSystemPromptChange,
                onTestConnection = onTestConnection,
                onSave = onSave,
            )
        }
    }
}

/**
 * 供应商表单页成功内容。
 *
 * 单页平铺承载全部字段，自上而下为连接配置、自定义请求头、模型配置、偏好与策略与动作区；字段的显隐
 * 与服务商协议对齐：接口格式是本项目额外提供的一项，Anthropic 版本仅在 Claude 格式出现，端点形态与
 * 联网搜索按协议族与端点方式决定。
 *
 * @param contentPadding 页面安全区边距
 * @param draft 表单草稿
 * @param isSaving 保存是否进行中
 * @param isTesting 连接测试是否进行中
 * @param notice 表单内提示
 * @param models 已拉取的模型标识列表
 * @param fetchingModels 模型列表是否正在拉取
 * @param onNameChange 名称变化回调
 * @param onFormatChange 接口格式变化回调
 * @param onBaseUrlChange 接口地址变化回调
 * @param onApiKeyChange API Key 变化回调
 * @param onEndpointModeChange 端点形态变化回调
 * @param onAnthropicVersionChange Anthropic 版本变化回调
 * @param onWebSearchChange 联网搜索开关回调
 * @param onAddHeader 添加请求头回调
 * @param onRemoveHeader 删除请求头回调
 * @param onHeaderNameChange 请求头名称变化回调
 * @param onHeaderValueChange 请求头取值变化回调
 * @param onModelChange 模型名输入变化回调
 * @param onSelectModel 模型列表选择回调
 * @param onFetchModels 拉取模型列表回调
 * @param onContextWindowChange 上下文窗口变化回调
 * @param onThinkingChange 思考开关变化回调
 * @param onReasoningEffortChange 思考强度变化回调
 * @param onEnabledChange 启用开关回调
 * @param onSystemPromptChange 系统提示变化回调
 * @param onTestConnection 测试连接回调
 * @param onSave 保存回调
 * @author Joker.X
 */
@Composable
private fun ProviderEditorContent(
    contentPadding: PaddingValues,
    draft: ProviderConfigDraft,
    isSaving: Boolean,
    isTesting: Boolean,
    notice: ProviderFormNotice?,
    models: List<String>,
    fetchingModels: Boolean,
    onNameChange: (String) -> Unit,
    onFormatChange: (String) -> Unit,
    onBaseUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onEndpointModeChange: (String) -> Unit,
    onAnthropicVersionChange: (String) -> Unit,
    onWebSearchChange: (Boolean) -> Unit,
    onAddHeader: () -> Unit,
    onRemoveHeader: (Int) -> Unit,
    onHeaderNameChange: (Int, String) -> Unit,
    onHeaderValueChange: (Int, String) -> Unit,
    onModelChange: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onFetchModels: () -> Unit,
    onContextWindowChange: (String) -> Unit,
    onSupportsVisionChange: (Boolean) -> Unit,
    onThinkingChange: (Boolean) -> Unit,
    onReasoningEffortChange: (ReasoningEffort) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onSystemPromptChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onSave: () -> Unit,
) {
    // 接口格式三选一，取值直接对应 Provider 协议类型。
    val formatValues = listOf(
        ProviderTypes.OPENAI_COMPATIBLE,
        ProviderTypes.ANTHROPIC,
        ProviderTypes.GEMINI,
    )
    val formatLabels = listOf(
        stringResource(AiImplRes.string.ai_provider_protocol_openai),
        stringResource(AiImplRes.string.ai_provider_protocol_anthropic),
        stringResource(AiImplRes.string.ai_provider_protocol_gemini),
    )
    val formatIndex = formatValues.indexOf(draft.providerType).coerceAtLeast(0)
    // 端点形态只对 OpenAI 兼容格式展示。
    val endpointModeValues = listOf(
        OpenAiEndpointMode.CHAT_COMPLETIONS,
        OpenAiEndpointMode.RESPONSES,
    )
    val endpointModeLabels = listOf(
        stringResource(AiImplRes.string.ai_provider_endpoint_chat),
        stringResource(AiImplRes.string.ai_provider_endpoint_responses),
    )
    val endpointModeIndex = endpointModeValues.indexOf(draft.openAiEndpointMode).coerceAtLeast(0)
    // 思考强度标签按当前可选强度生成，选中下标由当前草稿反查。
    val reasoningOptions = draft.selectableReasoningEfforts
    val effortLabels = reasoningOptions.map { effort -> reasoningEffortLabel(effort) }
    val effortIndex = reasoningOptions.indexOf(draft.reasoningEffort).coerceAtLeast(0)
    // 请求头展开状态由页面持有，切换接口格式不会收起编辑区。
    var headersExpanded by remember { mutableStateOf(false) }
    // 宽窗口加宽页面左右内边距，避免输入框在平板上横向拉得过长。
    val horizontalPadding = bp(
        xs = SpaceHorizontalMedium,
        sm = SpaceHorizontalMedium,
        md = SpaceHorizontalXLarge,
        lg = SpaceHorizontalXLarge,
    )
    MiuixPageLazyColumn(
        contentPadding = contentPadding,
        horizontalPadding = horizontalPadding,
        bottomSafeArea = false,
    ) {
        item {
            SectionHeading(
                titleResId = AiImplRes.string.ai_provider_section_connection,
                topSpacing = 0.dp,
            )
        }
        item {
            // 接口格式是连接配置区的首要选项，决定请求编解码实现与后续字段的显隐。
            AppCard {
                WindowDropdownPreference(
                    title = stringResource(AiImplRes.string.ai_provider_format),
                    items = formatLabels,
                    selectedIndex = formatIndex,
                    onSelectedIndexChange = { index ->
                        formatValues.getOrNull(index)?.let(onFormatChange)
                    },
                )
            }
        }
        item {
            // 配置名称：列表与输入栏模型标签都读取该名称。
            AppInputView(
                value = draft.providerName,
                onValueChange = onNameChange,
                title = stringResource(AiImplRes.string.ai_provider_name),
                showClearButton = true,
            )
        }
        item {
            // 接口地址：预置服务商已自动预填官方地址，自定义配置由用户填写。
            AppInputView(
                value = draft.baseUrl,
                onValueChange = onBaseUrlChange,
                title = stringResource(AiImplRes.string.ai_provider_base_url),
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        if (draft.apiKeyRequired) {
            item {
                // API Key 的明文查看由输入卡片自带的密码显隐负责。
                AppInputView(
                    value = draft.apiKey,
                    onValueChange = onApiKeyChange,
                    title = stringResource(AiImplRes.string.ai_provider_api_key),
                    showClearButton = true,
                    showPasswordToggle = true,
                )
            }
        }
        if (draft.supportsAnthropicVersion) {
            item {
                // Anthropic 协议版本作为请求头发送，Claude 格式下可单独调整。
                AppInputView(
                    value = draft.anthropicVersion,
                    onValueChange = onAnthropicVersionChange,
                    title = stringResource(AiImplRes.string.ai_provider_anthropic_version),
                    showClearButton = true,
                )
            }
        }
        if (draft.supportsEndpointMode || draft.supportsHostedWebSearch) {
            item {
                // 端点形态与联网搜索属于连接能力开关，按协议族与端点方式决定是否出现。
                AppCard {
                    AppListGroup {
                        if (draft.supportsEndpointMode) {
                            item {
                                WindowDropdownPreference(
                                    title = stringResource(AiImplRes.string.ai_provider_endpoint_mode),
                                    items = endpointModeLabels,
                                    selectedIndex = endpointModeIndex,
                                    onSelectedIndexChange = { index ->
                                        endpointModeValues.getOrNull(index)?.let(onEndpointModeChange)
                                    },
                                )
                            }
                        }
                        if (draft.supportsHostedWebSearch) {
                            item {
                                AppSwitchPreference(
                                    title = stringResource(AiImplRes.string.ai_provider_web_search),
                                    checked = draft.hostedWebSearchEnabled,
                                    onCheckedChange = onWebSearchChange,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            // 测试连接：只探测接口与密钥，不写入配置。
            AppCard {
                AppBasicComponent(
                    title = stringResource(
                        if (isTesting) {
                            AiImplRes.string.ai_provider_testing
                        } else {
                            AiImplRes.string.ai_provider_test
                        },
                    ),
                    enabled = !isTesting,
                    onClick = onTestConnection,
                )
            }
        }
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_headers)
        }
        item {
            ProviderHeadersSection(
                headers = draft.customHeaders,
                expanded = headersExpanded,
                onExpandedChange = { expanded -> headersExpanded = expanded },
                onAdd = onAddHeader,
                onRemove = onRemoveHeader,
                onNameChange = onHeaderNameChange,
                onValueChange = onHeaderValueChange,
            )
        }
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_model)
        }
        item {
            // 模型标识：可从接口拉取的模型列表中选择，拉取不可用时手动输入兜底。
            ProviderModelField(
                value = draft.model,
                models = models,
                fetching = fetchingModels,
                onModelChange = onSelectModel,
                onFetchModels = onFetchModels,
            )
        }
        item {
            // 上下文窗口按 Token 计，留空表示使用模型默认值。
            AppInputView(
                value = draft.contextWindow,
                onValueChange = onContextWindowChange,
                title = stringResource(AiImplRes.string.ai_provider_context_window),
                label = stringResource(AiImplRes.string.ai_provider_context_window_hint),
                showClearButton = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        item {
            // 图片能力默认开启；关闭后请求与观察都不再携带图片。
            AppCard {
                AppSwitchPreference(
                    title = stringResource(AiImplRes.string.ai_provider_support_vision),
                    summary = stringResource(AiImplRes.string.ai_provider_support_vision_summary),
                    checked = draft.supportsVision,
                    onCheckedChange = onSupportsVisionChange,
                )
            }
        }
        item {
            // 思考开关与强度受模型能力约束：强制思考的模型不能关闭开关。
            AppCard {
                AppListGroup {
                    item {
                        AppSwitchPreference(
                            title = stringResource(AiImplRes.string.ai_provider_thinking),
                            // 强制思考的模型不可关闭，只有该状态需要说明。
                            summary = if (draft.thinkingLocked) {
                                stringResource(AiImplRes.string.ai_provider_thinking_mandatory)
                            } else {
                                null
                            },
                            checked = draft.thinkingLocked || draft.thinkingEnabled,
                            onCheckedChange = onThinkingChange,
                            enabled = !draft.thinkingLocked,
                        )
                    }
                    item {
                        WindowDropdownPreference(
                            title = stringResource(AiImplRes.string.ai_provider_effort),
                            items = effortLabels,
                            selectedIndex = effortIndex,
                            enabled = draft.thinkingEnabled || draft.thinkingLocked,
                            onSelectedIndexChange = { index ->
                                reasoningOptions.getOrNull(index)?.let(onReasoningEffortChange)
                            },
                        )
                    }
                }
            }
        }
        item {
            SectionHeading(titleResId = AiImplRes.string.ai_provider_section_policy)
        }
        item {
            // 启用开关：停用后该配置不再出现在对话页模型菜单，也不参与运行期配置选择。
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
            // 系统提示留空时使用 Agent 层默认提示，多行卡片固定高度并随列表滚动。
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
                // 表单内提示：成功使用主色，失败使用错误色。
                AppText(
                    text = notice.message,
                    level = AppTextLevel.SECONDARY,
                    color = if (notice.success) AppColors.primary else AppColors.error,
                    modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
                )
            }
        }
        item {
            // 保存入口：校验与持久化由 ViewModel 完成，保存过程中禁用避免重复提交。
            AppButton(
                text = stringResource(
                    if (isSaving) {
                        AiImplRes.string.ai_provider_saving
                    } else {
                        AiImplRes.string.ai_provider_save
                    },
                ),
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
                style = AppButtonStyle.FILLED,
            )
        }
    }
}

/**
 * 思考强度的展示文案。
 *
 * 关闭与默认两项使用本地化文案，其余强度沿用协议契约中的展示名。
 *
 * @param effort 思考强度
 * @return 展示文案
 * @author Joker.X
 */
@Composable
private fun reasoningEffortLabel(effort: ReasoningEffort): String = when (effort) {
    ReasoningEffort.OFF -> stringResource(AiImplRes.string.ai_provider_effort_off)
    ReasoningEffort.DEFAULT -> stringResource(AiImplRes.string.ai_provider_effort_default)
    else -> effort.displayName
}

/**
 * 表单页预览参数提供者。
 *
 * 覆盖编辑已有配置与新增自定义配置两种状态。
 *
 * @author Joker.X
 */
internal class ProviderEditorPreviewParameterProvider :
    PreviewParameterProvider<ProviderConfigDraft> {

    /** 两种稳定的表单草稿。 */
    override val values: Sequence<ProviderConfigDraft>
        get() = sequenceOf(
            ProviderConfigDraft.fromConfig(previewProviderConfigs.first()).copy(
                customHeaders = listOf(ProviderCustomHeader(name = "X-Api-Version", value = "1")),
            ),
            ProviderConfigDraft.fromProfile(previewProviderProfiles.first()),
        )
}

/**
 * 供应商表单页浅色预览。
 *
 * @param draft 预览用表单草稿
 * @author Joker.X
 */
@ScreenPreview
@Composable
private fun ProviderEditorScreenPreview(
    @PreviewParameter(ProviderEditorPreviewParameterProvider::class) draft: ProviderConfigDraft,
) {
    AppTheme {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = draft,
        )
    }
}

/**
 * 供应商表单页深色预览。
 *
 * @param draft 预览用表单草稿
 * @author Joker.X
 */
@ScreenPreviewDark
@Composable
private fun ProviderEditorScreenPreviewDark(
    @PreviewParameter(ProviderEditorPreviewParameterProvider::class) draft: ProviderConfigDraft,
) {
    AppTheme(darkTheme = true) {
        ProviderEditorScreen(
            uiState = ProviderEditorUiState.Success,
            draft = draft,
        )
    }
}
