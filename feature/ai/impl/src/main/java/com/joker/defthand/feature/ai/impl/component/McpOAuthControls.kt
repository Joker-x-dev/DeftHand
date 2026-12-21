package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupContent
import com.joker.defthand.core.ui.component.expandable.AppExpandableGroupHeader
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.list.AppListGroup
import com.joker.defthand.core.ui.component.form.animatedFormItem
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.model.McpOAuthCredentialSummary
import com.joker.defthand.feature.ai.impl.model.McpOAuthFlowState
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * OAuth 客户端高级选项输入区。
 *
 * 包含预注册 Client ID、Client Secret 与 Scope 覆盖三项，Secret 以密码输入并支持显隐查看。
 * 说明文字放在分组标题行，展开后输入卡片与页面基础输入卡片同宽对齐；展开状态由调用方托管，
 * 输入值通过回调上抛到 ViewModel 草稿或凭据存储。
 *
 * @param expanded 是否展开输入项
 * @param onToggleExpanded 切换展开状态
 * @param clientId 预注册 Client ID
 * @param onClientIdChange Client ID 变化回调
 * @param clientSecret 预注册 Client Secret
 * @param onClientSecretChange Client Secret 变化回调
 * @param scope Scope 覆盖
 * @param onScopeChange Scope 变化回调
 * @param enabled 是否可编辑
 * @author Joker.X
 */
@Composable
internal fun McpOAuthAdvancedFields(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    clientId: String,
    onClientIdChange: (String) -> Unit,
    clientSecret: String,
    onClientSecretChange: (String) -> Unit,
    scope: String,
    onScopeChange: (String) -> Unit,
    enabled: Boolean,
) {
    AppColumn(
        fillMaxWidth = true,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            AppExpandableGroupHeader(
                title = stringResource(AiImplRes.string.ai_mcp_oauth_advanced),
                summary = stringResource(AiImplRes.string.ai_mcp_oauth_advanced_summary),
                expanded = expanded,
                onExpandedChange = { onToggleExpanded() },
                enabled = enabled,
                arrowColor = AppColors.onSurfaceVariantActions,
            )
        }
        AppExpandableGroupContent(expanded = expanded) {
            AppColumn(
                verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
            ) {
                McpOAuthInputs(
                    clientId = clientId,
                    onClientIdChange = onClientIdChange,
                    clientSecret = clientSecret,
                    onClientSecretChange = onClientSecretChange,
                    scope = scope,
                    onScopeChange = onScopeChange,
                    enabled = enabled,
                    hasSecret = false,
                )
            }
        }
    }
}

/**
 * 编辑器内的 OAuth 授权流程状态卡。
 *
 * 状态说明与可执行操作按设置行分组：发现授权服务或失败时只保留取消，等待浏览器回调时提供
 * 重新打开浏览器与取消；失败说明使用错误色。操作回调沿用编辑器传入的授权流程事件。
 *
 * @param flow 当前授权流程状态
 * @param enabled 是否允许操作
 * @param onOpenBrowser 重新打开浏览器
 * @param onCancel 取消授权
 * @author Joker.X
 */
@Composable
internal fun McpOAuthEditorFlowCard(
    flow: McpOAuthFlowState,
    enabled: Boolean,
    onOpenBrowser: () -> Unit,
    onCancel: () -> Unit,
) {
    val statusText = when (flow) {
        McpOAuthFlowState.Idle -> return
        McpOAuthFlowState.Discovering -> stringResource(AiImplRes.string.ai_mcp_oauth_discovering)
        is McpOAuthFlowState.WaitingForBrowser -> stringResource(AiImplRes.string.ai_mcp_oauth_waiting_browser)
        is McpOAuthFlowState.Failed -> stringResource(AiImplRes.string.ai_mcp_oauth_failed, flow.message)
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppListGroup {
            item(key = "mcp-oauth-flow-status") {
                AppBasicComponent(
                    title = stringResource(AiImplRes.string.ai_mcp_oauth_status_title),
                    summary = statusText,
                    summaryColor = if (flow is McpOAuthFlowState.Failed) AppColors.error else null,
                )
            }
            animatedFormItem("mcp-oauth-flow-open-browser", flow is McpOAuthFlowState.WaitingForBrowser) {
                AppBasicComponent(
                    title = stringResource(AiImplRes.string.ai_mcp_oauth_open_browser),
                    titleColor = AppColors.primary,
                    enabled = enabled,
                    onClick = onOpenBrowser,
                )
            }
            item(key = "mcp-oauth-flow-cancel") {
                AppBasicComponent(
                    title = stringResource(AiImplRes.string.ai_mcp_cancel),
                    titleColor = AppColors.primary,
                    enabled = enabled,
                    onClick = onCancel,
                )
            }
        }
    }
}

/**
 * OAuth 授权流程状态展示区。
 *
 * 发现授权服务与等待浏览器时展示进度文案与取消入口；等待期间允许重新打开授权地址；
 * 失败时展示错误并用错误色提示。回调均来自 ViewModel 的授权流程。
 *
 * @param flow 当前授权流程状态
 * @param enabled 是否允许操作
 * @param onOpenBrowser 重新打开浏览器
 * @param onCancel 取消授权
 * @author Joker.X
 */
@Composable
internal fun McpOAuthFlowSection(
    flow: McpOAuthFlowState,
    enabled: Boolean,
    onOpenBrowser: () -> Unit,
    onCancel: () -> Unit,
) {
    when (flow) {
        McpOAuthFlowState.Idle -> Unit
        McpOAuthFlowState.Discovering -> {
            AppText(
                text = stringResource(AiImplRes.string.ai_mcp_oauth_discovering),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
            )
            AppTextButton(
                text = stringResource(AiImplRes.string.ai_mcp_cancel),
                onClick = onCancel,
                enabled = enabled,
            )
        }

        is McpOAuthFlowState.WaitingForBrowser -> {
            AppText(
                text = stringResource(AiImplRes.string.ai_mcp_oauth_waiting_browser),
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurfaceVariantSummary,
            )
            AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_mcp_oauth_open_browser),
                    onClick = onOpenBrowser,
                    enabled = enabled,
                )
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_mcp_cancel),
                    onClick = onCancel,
                    enabled = enabled,
                )
            }
        }

        is McpOAuthFlowState.Failed -> {
            AppText(
                text = stringResource(AiImplRes.string.ai_mcp_oauth_failed, flow.message),
                level = AppTextLevel.CAPTION,
                color = AppColors.error,
            )
            AppTextButton(
                text = stringResource(AiImplRes.string.ai_mcp_cancel),
                onClick = onCancel,
                enabled = enabled,
            )
        }
    }
}

/**
 * OAuth 凭据状态与账户操作区。
 *
 * 只展示授权状态、Scope 与是否需要重新授权；授权中显示等待提示与取消，已授权可清除或重新授权，
 * 未授权显示授权入口。访问令牌、刷新令牌与客户端密钥不进入界面文案。
 *
 * @param credential 凭据非敏感摘要，null 表示尚未授权
 * @param authorizing 是否正在授权
 * @param flow 当前授权流程状态
 * @param enabled 是否允许发起操作
 * @param onAuthorize 发起授权
 * @param onClear 清除授权
 * @param onOpenBrowser 重新打开浏览器
 * @param onCancel 取消授权
 * @author Joker.X
 */
@Composable
internal fun McpOAuthAccountControls(
    credential: McpOAuthCredentialSummary?,
    authorizing: Boolean,
    flow: McpOAuthFlowState,
    enabled: Boolean,
    onAuthorize: () -> Unit,
    onClear: () -> Unit,
    onOpenBrowser: () -> Unit,
    onCancel: () -> Unit,
) {
    val authorized = credential?.isAuthorized == true
    val needsReauth = credential?.needsReauthorization == true
    // 授权流程状态由其专门区域展示，状态摘要只在流程空闲时显示，避免同一提示出现两次。
    val summary = when {
        flow !is McpOAuthFlowState.Idle -> null
        authorized -> {
            val scope = credential.scope.trim()
            if (scope.isNotEmpty()) {
                stringResource(AiImplRes.string.ai_mcp_oauth_status_authorized_scope, scope)
            } else {
                stringResource(AiImplRes.string.ai_mcp_oauth_status_authorized)
            }
        }

        needsReauth -> stringResource(AiImplRes.string.ai_mcp_oauth_status_reauth)
        else -> stringResource(AiImplRes.string.ai_mcp_oauth_status_unauthorized)
    }
    AppColumn(
        fillMaxWidth = true,
        verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall),
    ) {
        AppText(
            text = stringResource(AiImplRes.string.ai_mcp_oauth_status_title),
            level = AppTextLevel.LABEL,
            color = AppColors.onSurfaceVariantSummary,
        )
        summary?.let { text ->
            AppText(
                text = text,
                level = AppTextLevel.CAPTION,
                color = AppColors.onSurface,
            )
        }
        McpOAuthFlowSection(flow = flow, enabled = enabled, onOpenBrowser = onOpenBrowser, onCancel = onCancel)
        when {
            authorizing -> Unit
            authorized -> {
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_mcp_oauth_action_clear),
                    onClick = onClear,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppTextButton(
                    text = stringResource(AiImplRes.string.ai_mcp_oauth_action_reauthorize),
                    onClick = onAuthorize,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    tone = AppTextButtonTone.PRIMARY,
                )
            }

            else -> {
                AppTextButton(
                    text = stringResource(
                        if (needsReauth) AiImplRes.string.ai_mcp_oauth_action_reauthorize else AiImplRes.string.ai_mcp_oauth_action_authorize,
                    ),
                    onClick = onAuthorize,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    tone = AppTextButtonTone.PRIMARY,
                )
            }
        }
    }
}

/**
 * OAuth 高级选项浅色与深色预览。
 *
 * 展示分组标题的说明与展开后的三个输入项，用于检查密码显隐、输入间距与说明换行。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpOAuthAdvancedFieldsPreview() {
    AppTheme {
        AppColumn(padding = SpacePaddingLarge) {
            var clientId by rememberSaveable { mutableStateOf("client-123") }
            var clientSecret by rememberSaveable { mutableStateOf("secret") }
            var scope by rememberSaveable { mutableStateOf("notes:read notes:write") }
            McpOAuthAdvancedFields(
                expanded = true,
                onToggleExpanded = {},
                clientId = clientId,
                onClientIdChange = { clientId = it },
                clientSecret = clientSecret,
                onClientSecretChange = { clientSecret = it },
                scope = scope,
                onScopeChange = { scope = it },
                enabled = true,
            )
        }
    }
}

/**
 * 编辑器 OAuth 流程状态卡浅色与深色预览。
 *
 * 同时展示发现授权服务、等待浏览器与授权失败三种非空闲状态，用于检查状态说明、
 * 错误色与可执行设置行的排布。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpOAuthEditorFlowCardPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            McpOAuthEditorFlowCard(
                flow = McpOAuthFlowState.Discovering,
                enabled = true,
                onOpenBrowser = {},
                onCancel = {},
            )
            McpOAuthEditorFlowCard(
                flow = McpOAuthFlowState.WaitingForBrowser("https://auth.example.com/authorize"),
                enabled = true,
                onOpenBrowser = {},
                onCancel = {},
            )
            McpOAuthEditorFlowCard(
                flow = McpOAuthFlowState.Failed("授权服务暂时不可用"),
                enabled = true,
                onOpenBrowser = {},
                onCancel = {},
            )
        }
    }
}

/**
 * OAuth 授权状态区预览。
 *
 * 同时展示已授权、等待浏览器与失败状态，便于检查文案、错误色与按钮排布。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpOAuthAccountControlsPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            McpOAuthAccountControls(
                credential = McpOAuthCredentialSummary(isAuthorized = true, scope = "notes:read"),
                authorizing = false,
                flow = McpOAuthFlowState.Idle,
                enabled = true,
                onAuthorize = {},
                onClear = {},
                onOpenBrowser = {},
                onCancel = {},
            )
            McpOAuthAccountControls(
                credential = null,
                authorizing = true,
                flow = McpOAuthFlowState.WaitingForBrowser("https://auth.example.com/authorize"),
                enabled = true,
                onAuthorize = {},
                onClear = {},
                onOpenBrowser = {},
                onCancel = {},
            )
            McpOAuthAccountControls(
                credential = McpOAuthCredentialSummary(isAuthorized = false, needsReauthorization = true),
                authorizing = false,
                flow = McpOAuthFlowState.Failed("授权服务暂时不可用"),
                enabled = true,
                onAuthorize = {},
                onClear = {},
                onOpenBrowser = {},
                onCancel = {},
            )
        }
    }
}

/**
 * 编辑页与底部表单共用的 OAuth 输入项，存储的密钥不回填。
 * @param clientId 客户端标识
 * @param onClientIdChange 标识变化事件
 * @param clientSecret 新密钥
 * @param onClientSecretChange 密钥变化事件
 * @param scope 权限范围
 * @param onScopeChange 范围变化事件
 * @param enabled 是否允许输入
 * @param hasSecret 是否提示留空沿用存储的密钥
 */
@Composable
internal fun McpOAuthInputs(
    clientId: String,
    onClientIdChange: (String) -> Unit,
    clientSecret: String,
    onClientSecretChange: (String) -> Unit,
    scope: String,
    onScopeChange: (String) -> Unit,
    enabled: Boolean,
    hasSecret: Boolean,
) {
    AppInputView(
        value = clientId,
        onValueChange = onClientIdChange,
        title = stringResource(AiImplRes.string.ai_mcp_oauth_client_id),
        enabled = enabled,
        showClearButton = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
    )
    AppInputView(
        value = clientSecret,
        onValueChange = onClientSecretChange,
        title = stringResource(
            if (hasSecret) AiImplRes.string.ai_mcp_oauth_client_secret_saved else AiImplRes.string.ai_mcp_oauth_client_secret,
        ),
        enabled = enabled,
        showClearButton = true,
        showPasswordToggle = true,
        initialPasswordVisible = false,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    AppInputView(
        value = scope,
        onValueChange = onScopeChange,
        title = stringResource(AiImplRes.string.ai_mcp_oauth_scope),
        enabled = enabled,
        showClearButton = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
    )
}
