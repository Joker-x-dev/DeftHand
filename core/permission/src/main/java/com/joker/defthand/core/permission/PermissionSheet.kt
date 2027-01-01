package com.joker.defthand.core.permission

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import com.joker.defthand.core.ui.component.button.AppButtonStyle
import com.joker.defthand.core.ui.component.button.AppButton
import com.joker.defthand.core.ui.component.preference.AppArrowPreference
import com.joker.defthand.core.ui.component.text.AppText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.first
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
import com.joker.defthand.core.ui.component.card.AppCard

/**
 * 统一权限缺失弹层内容。
 *
 * 由 `AppBottomSheetState` 的底部弹层承载，标题「权限缺失」由弹层头部展示；
 * 内容按模式列出必须能力与可选增强，必须能力全部就绪时自动回调放行。
 *
 * 授权结果统一取自 [CapabilityState]，弹层不自行探测系统权限，保证与
 * [PermissionGate] 的模式校验判定完全一致。
 *
 * @param request 功能能力需求
 * @param onPrivilege 点击高级权限时交接到应用内连接页
 * @param onCenter 前往权限中心并保留原请求
 * @param onFinish 结束回调：全部必须能力就绪为 true，放弃为 false
 * @author Joker.X
 */
@Composable
fun PermissionSheet(
    request: CapabilityRequest,
    onPrivilege: () -> Unit = SystemEntry::toPrivilegeService,
    onCenter: () -> Unit = SystemEntry::toPermissionCenter,
    onFinish: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    // 弹层一次展示必须能力与可选增强，统一订阅同一份授权结果。
    val scopedCapabilities = request.observed
    val owner = LocalLifecycleOwner.current
    var grants by remember(request) { mutableStateOf(CapabilityState.snapshot(scopedCapabilities)) }
    // 系统设置页可能在后台更新授权，宿主恢复交互后再复检并放行前台服务。
    LaunchedEffect(owner, request) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            CapabilityState.observe(scopedCapabilities).first { snapshot ->
                grants = snapshot
                request.resolve(snapshot) != null
            }
            onFinish(true)
        }
    }
    val ready = request.resolve(grants) != null
    val paths = remember(request) { request.paths.distinct() }
    var selected by rememberSaveable(request) { mutableIntStateOf(paths.indexOf(request.suggested(grants))) }
    val required = paths.getOrNull(selected) ?: request.suggested(grants)
    val optional = request.optional - request.paths.flatten().toSet()

    // 应用内导航前释放全局面板，避免遮挡连接页。
    val launch: (Capability) -> Unit = { capability ->
        if (capability == Capability.PRIVILEGE || capability == Capability.ROOT) {
            onPrivilege()
        } else {
            CapabilityLauncher.launch(context, capability)
        }
    }
    val firstMissing = required.firstOrNull { !grants[it] }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacePaddingLarge)
            .padding(
                top = SpaceVerticalSmall,
                bottom = sheetBottomSpace() + SpaceVerticalMedium,
            ),
    ) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            required.forEach { capability ->
                CapabilityRow(
                    capability = capability,
                    required = true,
                    granted = grants[capability],
                    onClick = { launch(capability) },
                )
            }
        }
        if (paths.size > 1 && !ready) {
            Spacer(modifier = Modifier.height(SpaceVerticalMedium))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                paths.forEachIndexed { index, path ->
                    if (path != required) {
                        AppArrowPreference(
                            title = stringResource(R.string.permission_alternative_path),
                            summary = path.map { stringResource(it.nameResId) }.joinToString(" + "),
                            onClick = { selected = index },
                        )
                    }
                }
            }
        }
        if (optional.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SpaceVerticalMedium))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                optional.forEach { capability ->
                    CapabilityRow(
                        capability = capability,
                        required = false,
                        granted = grants[capability],
                        onClick = { launch(capability) },
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(SpaceVerticalLarge))
        val actions: @Composable (Modifier) -> Unit = { buttonModifier ->
            AppButton(
                modifier = buttonModifier,
                style = AppButtonStyle.OUTLINED,
                onClick = onCenter,
            ) {
                AppText(text = stringResource(R.string.permission_action_manage))
            }
            AppButton(
                modifier = buttonModifier,
                onClick = { firstMissing?.let { launch(it) } },
                style = AppButtonStyle.FILLED,
            ) {
                AppText(text = stringResource(R.string.permission_action_grant_continue))
            }
        }
        if (LocalDensity.current.fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(SpaceVerticalMedium)) {
                actions(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(SpaceHorizontalMedium)) {
                actions(Modifier.weight(1f))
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
    val status = stringResource(
        if (granted) R.string.permission_capability_ready else R.string.permission_capability_missing,
    )
    val stacked = LocalDensity.current.fontScale >= 1.3f
    val description = stringResource(capability.summaryResId)
    AppArrowPreference(
        title = "${stringResource(capability.nameResId)} · $marker",
        summary = if (stacked) "$status\n$description" else description,
        onClick = onClick,
        // 已就绪的能力禁用该行，避免重复操作。
        enabled = !granted,
        endActions = {
            if (!stacked) AppText(
                text = status,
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
        PermissionSheet(request = CapabilityRequest.all(PermissionMode.RECORD.required), onFinish = {})
    }
}
