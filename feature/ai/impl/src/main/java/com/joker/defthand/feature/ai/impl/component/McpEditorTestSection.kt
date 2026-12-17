package com.joker.defthand.feature.ai.impl.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.designsystem.component.AppColumn
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.ui.component.button.AppTextButton
import com.joker.defthand.core.ui.component.button.AppTextButtonTone
import com.joker.defthand.core.ui.component.text.AppText
import com.joker.defthand.core.ui.component.text.AppTextLevel
import com.joker.defthand.feature.ai.impl.model.McpServerTestState
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * MCP 服务器连接测试区。
 *
 * 提供测试入口并就地展示结果：成功时给出协商后的协议版本与工具数量，使用户在保存前确认地址、
 * 凭据与工具清单可用；失败时展示分类后的原因与服务端说明摘要。
 *
 * @param state 测试状态
 * @param enabled 是否允许发起测试
 * @param onTest 测试回调
 * @author Joker.X
 */
@Composable
internal fun McpTestSection(
    state: McpServerTestState,
    enabled: Boolean,
    onTest: () -> Unit,
) {
    val running = state == McpServerTestState.Running
    val resultText = when (state) {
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
    AppColumn {
        AppTextButton(
            text = stringResource(
                if (running) {
                    AiImplRes.string.ai_mcp_testing
                } else {
                    AiImplRes.string.ai_mcp_test
                },
            ),
            onClick = onTest,
            enabled = enabled && !running,
            tone = AppTextButtonTone.FILLED,
        )
        if (resultText != null) {
            AppText(
                text = resultText,
                level = AppTextLevel.CAPTION,
                color = if (state is McpServerTestState.Failure) {
                    AppColors.error
                } else {
                    AppColors.onSurfaceVariantSummary
                },
                modifier = Modifier.padding(horizontal = SpacePaddingLarge),
            )
        }
    }
}

/** 测试失败说明最大展示字符数。 */
private const val MAX_TEST_DETAIL_CHARS = 120
