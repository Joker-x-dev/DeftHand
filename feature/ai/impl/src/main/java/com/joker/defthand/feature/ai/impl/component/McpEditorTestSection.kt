package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.ui.component.card.AppCard
import com.joker.defthand.core.ui.component.list.AppBasicComponent
import com.joker.defthand.core.ui.component.preference.AppStatusSwitchingPreference
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.runtime.mcp.client.McpFailureCode
import com.joker.defthand.feature.ai.impl.R as AiImplRes

/**
 * MCP 服务器连接测试区。
 *
 * 测试入口采用表单的设置行卡片，标题保持动作名称，摘要就地显示结果：运行中显示进度说明，
 * 成功时给出协商后的协议版本与工具数量，失败时以错误色展示分类后的原因与服务端说明摘要。
 *
 * @param state 测试状态
 * @param enabled 是否允许发起测试
 * @param validationMessage 阻止测试的首个错误，长表单在测试入口同步提示
 * @param onTest 测试回调
 * @author Joker.X
 */
@Composable
internal fun McpTestSection(
    state: McpServerTestState,
    enabled: Boolean,
    onTest: () -> Unit,
    validationMessage: String? = null,
) {
    val running = state == McpServerTestState.Running
    val resultText = validationMessage ?: when (state) {
        McpServerTestState.Idle -> null
        McpServerTestState.Running -> stringResource(AiImplRes.string.ai_mcp_testing)
        is McpServerTestState.Success -> stringResource(
            AiImplRes.string.ai_mcp_test_success,
            state.protocolVersion,
            state.toolCount,
        ) + if (state.truncated) {
            stringResource(AiImplRes.string.ai_mcp_test_truncated)
        } else {
            ""
        }

        is McpServerTestState.Failure -> {
            if (state.oauthDetected) {
                stringResource(AiImplRes.string.ai_mcp_oauth_detected_hint)
            } else {
                stringResource(
                    AiImplRes.string.ai_mcp_test_failure,
                    stringResource(mcpFailureTextRes(state.code)),
                    state.detail.take(MAX_TEST_DETAIL_CHARS),
                )
            }
        }
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        if (running) {
            AppStatusSwitchingPreference(
                title = stringResource(AiImplRes.string.ai_mcp_test),
                status = stringResource(AiImplRes.string.ai_mcp_testing),
                switching = true,
            )
        } else {
            AppBasicComponent(
                title = stringResource(AiImplRes.string.ai_mcp_test),
                summary = resultText,
                summaryColor = when {
                    validationMessage != null || state is McpServerTestState.Failure -> AppColors.error
                    resultText != null -> AppColors.onSurfaceVariantSummary
                    else -> null
                },
                enabled = enabled,
                onClick = onTest,
            )
        }
    }
}

/** 测试失败说明最大展示字符数。 */
private const val MAX_TEST_DETAIL_CHARS = 120

/**
 * 连接测试结果浅色与深色预览。
 *
 * 展示成功、失败与检测到 OAuth 要求三种摘要，用于检查结果文字的颜色、换行与设置行对齐。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun McpTestSectionPreview() {
    AppTheme {
        AppColumn(
            padding = SpacePaddingLarge,
            verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium),
        ) {
            McpTestSection(
                state = McpServerTestState.Success(
                    protocolVersion = "2026-07-28",
                    serverName = "Weather API",
                    toolCount = 12,
                ),
                enabled = true,
                onTest = {},
            )
            McpTestSection(
                state = McpServerTestState.Failure(
                    code = McpFailureCode.HTTP_STATUS,
                    detail = "HTTP 401",
                ),
                enabled = true,
                onTest = {},
            )
            McpTestSection(
                state = McpServerTestState.Failure(
                    code = McpFailureCode.OAUTH_REAUTH_REQUIRED,
                    detail = "auth required",
                    oauthDetected = true,
                ),
                enabled = true,
                onTest = {},
            )
        }
    }
}
