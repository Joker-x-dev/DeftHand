package com.joker.defthand.core.permission

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.joker.defthand.core.permission.R
import com.joker.defthand.core.designsystem.annotation.ComponentPreviewLightAndDark
import com.joker.defthand.core.designsystem.theme.AppColors
import com.joker.defthand.core.designsystem.theme.AppTextStyles
import com.joker.defthand.core.designsystem.theme.AppTheme
import com.joker.defthand.core.designsystem.theme.SpaceHorizontalMedium
import com.joker.defthand.core.designsystem.theme.SpacePaddingLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalLarge
import com.joker.defthand.core.designsystem.theme.SpaceVerticalMedium
import com.joker.defthand.core.designsystem.theme.SpaceVerticalSmall
import com.joker.defthand.core.ui.component.sheet.sheetBottomSpace
import io.github.suqi8.coui.kmp.basic.Button
import io.github.suqi8.coui.kmp.basic.ButtonDefaults
import com.joker.defthand.core.ui.component.card.AppCard
import io.github.suqi8.coui.kmp.basic.Text
import io.github.suqi8.coui.kmp.preference.ArrowPreference

/**
 * 统一权限缺失弹层内容。
 *
 * 由 `AppBottomSheetState` 的底部弹层承载，标题「权限缺失」由弹层头部展示；
 * 内容按模式列出必须能力与可选增强，必须能力全部就绪时自动回调放行。
 *
 * 授权结果统一取自 [CapabilityState]，弹层不自行探测系统权限，保证与
 * [PermissionGate] 的模式校验判定完全一致。
 *
 * @param mode 模式
 * @param onFinish 结束回调：全部必须能力就绪为 true，放弃为 false
 * @author Joker.X
 */
@Composable
fun PermissionSheet(
    mode: PermissionMode,
    onFinish: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    // 弹层一次展示必须能力与可选增强，统一订阅同一份授权结果。
    val scopedCapabilities = remember(mode) { mode.required.toSet() + mode.optional }
    val grantsFlow = remember(scopedCapabilities) { CapabilityState.observe(scopedCapabilities) }
    val grants by grantsFlow.collectAsState(
        initial = remember(scopedCapabilities) { CapabilityState.snapshot(scopedCapabilities) },
    )
    val ready = grants.isReady(mode.required)

    // 必须能力全部就绪后自动放行并关闭弹层。
    LaunchedEffect(ready) {
        if (ready) onFinish(true)
    }

    val firstMissing = mode.required.firstOrNull { !grants[it] }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpacePaddingLarge)
            .padding(
                top = SpaceVerticalSmall,
                bottom = sheetBottomSpace() + SpaceVerticalMedium,
            ),
    ) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            mode.required.forEach { capability ->
                CapabilityRow(
                    capability = capability,
                    required = true,
                    granted = grants[capability],
                    onClick = { CapabilityLauncher.launch(context, capability) },
                )
            }
        }
        if (mode.optional.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SpaceVerticalMedium))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                mode.optional.forEach { capability ->
                    CapabilityRow(
                        capability = capability,
                        required = false,
                        granted = grants[capability],
                        onClick = { CapabilityLauncher.launch(context, capability) },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(SpaceVerticalLarge))
        // 主次按钮并排：次要操作在左，主操作在右。
        Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium)) {
            Button(
                modifier = Modifier.weight(1f),
                onClick = {
                    onFinish(false)
                    SystemEntry.toPermissionCenter()
                },
            ) {
                Text(text = stringResource(R.string.permission_action_manage))
            }
            Button(
                modifier = Modifier.weight(1f),
                onClick = { firstMissing?.let { CapabilityLauncher.launch(context, it) } },
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(text = stringResource(R.string.permission_action_grant_continue))
            }
        }
    }
}

/**
 * 单条能力行。
 *
 * 使用 ArrowPreference 展示名称、说明与状态，不额外引入图标。
 *
 * @param capability 能力
 * @param required 是否为必须能力
 * @param granted 是否已就绪
 * @param onClick 点击开通回调
 * @author Joker.X
 */
@Composable
private fun CapabilityRow(
    capability: Capability,
    required: Boolean,
    granted: Boolean,
    onClick: () -> Unit,
) {
    val marker = stringResource(
        if (required) R.string.permission_capability_required else R.string.permission_capability_optional,
    )
    ArrowPreference(
        title = "${stringResource(capability.nameResId)} · $marker",
        summary = stringResource(capability.summaryResId),
        onClick = onClick,
        // 已就绪的能力禁用该行，避免重复操作。
        enabled = !granted,
        endActions = {
            Text(
                text = stringResource(
                    if (granted) R.string.permission_capability_ready else R.string.permission_capability_missing,
                ),
                style = AppTextStyles.body2,
                color = AppColors.onSurfaceVariantSummary,
            )
        },
    )
}

/**
 * 权限缺失弹层浅色与深色预览。
 *
 * @author Joker.X
 */
@ComponentPreviewLightAndDark
@Composable
private fun PermissionSheetPreview() {
    AppTheme {
        PermissionSheet(mode = PermissionMode.RECORD, onFinish = {})
    }
}
