package com.joker.defthand.feature.ai.impl.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.form.AppFormBottomSheet
import com.joker.defthand.core.ui.component.form.showAppFormBottomSheet
import com.joker.defthand.core.ui.component.input.AppInputView
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.api.model.agent.ProviderCustomHeader
import com.joker.defthand.feature.ai.impl.component.McpOAuthInputs
import com.joker.defthand.feature.ai.impl.model.McpEditorError
import com.joker.defthand.feature.ai.impl.model.McpEditorErrorCode
import com.joker.defthand.feature.ai.impl.model.validateMcpHeader
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * MCP 子表单底部弹层。确认时才将草稿交给详情页。
 * @param title 令牌编辑标题
 * @param onConfirm 新令牌，留空表示清除认证
 */
internal fun showMcpTokenSheet(title: String, onConfirm: (String) -> Unit) {
    showAppFormBottomSheet(
        title = title,
        initial = "",
        validator = { emptyMap<Unit, Unit>() },
        onConfirm = onConfirm,
    ) { token, _, edit ->
        tokenInputs(token, edit)
    }
}

/**
 * 单次授权选项编辑草稿。
 * @property clientId 客户端标识
 * @property scope 授权范围
 * @property secret 新密钥，留空保留原值
 */
private data class OAuthOptions(val clientId: String, val scope: String, val secret: String = "")

/**
 * 编辑预注册客户端参数，三个覆盖项均可留空。
 * @param title 弹层标题
 * @param clientId 当前客户端标识
 * @param scope 当前授权范围
 * @param hasSecret 是否已有密钥
 * @param onConfirm 提交客户端标识、密钥与权限范围
 */
internal fun showMcpOAuthSheet(
    title: String,
    clientId: String,
    scope: String,
    hasSecret: Boolean,
    onConfirm: (String, String, String) -> Unit,
) {
    showAppFormBottomSheet(
        title = title,
        initial = OAuthOptions(clientId, scope),
        validator = { emptyMap<Unit, Unit>() },
        onConfirm = { onConfirm(it.clientId, it.secret, it.scope) },
    ) { draft, _, edit ->
        oauthInputs(draft, hasSecret, edit)
    }
}

/**
 * 展示输入项说明。
 * @param text 提示内容
 */
@Composable
private fun McpSheetHint(text: String) {
    AppText(
        text = text,
        level = AppTextLevel.CAPTION,
        color = AppColors.onSurfaceVariantSummary,
        modifier = Modifier.padding(horizontal = SpaceHorizontalMedium),
    )
}

/**
 * 请求头子表单仅在确认时回填父草稿，凭据不随导航参数传递。
 * @param title 新增或编辑标题
 * @param headers 当前服务器的请求头
 * @param id 编辑行标识，新增时为空
 * @param onConfirm 校验通过的请求头
 */
internal fun showMcpHeaderSheet(
    title: String,
    headers: Map<Int, ProviderCustomHeader>,
    id: Int?,
    onConfirm: (ProviderCustomHeader) -> Unit,
) {
    val initial = if (id == null) ProviderCustomHeader("", "") else headers[id] ?: return
    showAppFormBottomSheet(
        title = title,
        initial = initial,
        validator = { draft ->
            val issue = validateMcpHeader(headers, id, draft)
            if (issue == null) emptyMap() else mapOf(issue.code to issue)
        },
        errorIndex = { if (it == McpEditorErrorCode.HEADER_VALUE_INVALID) 1 else 0 },
        onConfirm = onConfirm,
    ) { draft, errors, edit ->
        headerInputs(draft, errors.values.firstOrNull(), edit)
    }
}

/**
 * 名称和密码输入使用独立条目，窄屏键盘展开时可定位到错误字段。
 * @param draft 请求头子草稿
 * @param issue 当前输入错误
 * @param edit 修改子草稿
 */
private fun LazyListScope.headerInputs(
    draft: ProviderCustomHeader,
    issue: McpEditorError?,
    edit: (ProviderCustomHeader) -> Unit,
) {
    val valueInvalid = issue?.code == McpEditorErrorCode.HEADER_VALUE_INVALID
    item(key = "name") {
        AppInputView(
            value = draft.name,
            onValueChange = { edit(draft.copy(name = it)) },
            title = stringResource(AiImplRes.string.ai_mcp_header_name),
            showClearButton = true,
            errorMessage = if (issue != null && !valueInvalid) mcpEditorErrorText(issue) else "",
        )
    }
    item(key = "value") {
        AppInputView(
            value = draft.value,
            onValueChange = { edit(draft.copy(value = it)) },
            title = stringResource(AiImplRes.string.ai_mcp_header_value),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            showClearButton = true,
            showPasswordToggle = true,
            initialPasswordVisible = false,
            errorMessage = if (issue != null && valueInvalid) mcpEditorErrorText(issue) else "",
        )
    }
}

/** 编辑请求头时的名称与遮挡取值预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun McpHeaderSheetPreview() {
    AppTheme {
        AppFormBottomSheet {
            headerInputs(ProviderCustomHeader("X-Tenant", "example"), null) {}
        }
    }
}

/**
 * 清除提示与令牌输入行。
 * @param token 新令牌
 * @param edit 更新子草稿
 */
private fun LazyListScope.tokenInputs(token: String, edit: (String) -> Unit) {
    item {
        McpSheetHint(stringResource(AiImplRes.string.ai_mcp_update_token_summary))
    }
    item {
        AppInputView(
            value = token,
            onValueChange = edit,
            title = stringResource(AiImplRes.string.ai_mcp_bearer_token),
            showClearButton = true,
            showPasswordToggle = true,
            initialPasswordVisible = false,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
    }
}

/**
 * 高级认证表单与整页编辑器共用输入项。
 * @param draft 覆盖参数草稿
 * @param hasSecret 是否有已存储的密钥
 * @param edit 更新子草稿
 */
private fun LazyListScope.oauthInputs(draft: OAuthOptions, hasSecret: Boolean, edit: (OAuthOptions) -> Unit) {
    item { McpSheetHint(stringResource(AiImplRes.string.ai_mcp_oauth_advanced_summary)) }
    item {
        AppColumn(verticalArrangement = Arrangement.spacedBy(SpaceVerticalSmall)) {
            McpOAuthInputs(
                clientId = draft.clientId,
                onClientIdChange = { edit(draft.copy(clientId = it)) },
                clientSecret = draft.secret,
                onClientSecretChange = { edit(draft.copy(secret = it)) },
                scope = draft.scope,
                onScopeChange = { edit(draft.copy(scope = it)) },
                enabled = true,
                hasSecret = hasSecret,
            )
        }
    }
}

/** 令牌留空提示及默认遮挡预览。 */
@ComponentPreviewLightAndDark
@Composable
private fun McpTokenSheetPreview() {
    AppTheme {
        AppFormBottomSheet { tokenInputs("example") {} }
    }
}

/** OAuth 高级选项预览，存储的密钥不回填。 */
@ComponentPreviewLightAndDark
@Composable
private fun McpOAuthSheetPreview() {
    AppTheme {
        AppFormBottomSheet {
            oauthInputs(OAuthOptions("sample-client", "read"), hasSecret = true) {}
        }
    }
}
