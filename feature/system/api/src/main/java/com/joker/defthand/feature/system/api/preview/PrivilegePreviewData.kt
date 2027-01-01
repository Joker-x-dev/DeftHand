package com.joker.defthand.feature.system.api.preview

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.automation.privilege.PrivilegeSource
import com.joker.defthand.core.automation.privilege.shizuku.ShizukuSnapshot
import com.joker.defthand.core.automation.privilege.PrivilegeUiState

/**
 * 执行通道状态预览数据。
 *
 * 权限中心与工作模式页都按通道授权状态展示不同分支，默认状态是「全部未就绪」，
 * 无法覆盖已连接 Shizuku、Root 可用等分支，因此在此提供三种通道组合。
 *
 * @author Joker.X
 */

/** Shizuku 已安装并授权、无障碍已连接的状态。 */
val previewPrivilegeShizukuConnected: PrivilegeUiState = PrivilegeUiState(
    privilegeConnected = true,
    privilegeSource = PrivilegeSource.SHELL,
    automationRunning = true,
    shizuku = ShizukuSnapshot(installed = true, running = true, authorized = true, version = 13),
    a11yRunning = true,
    a11yEnabled = true,
    rootProbing = false,
    writeSecureSettingsGranted = true,
)

/** Root 可用、尚未连接特权服务的状态。 */
val previewPrivilegeRootAvailable: PrivilegeUiState = PrivilegeUiState(
    shizuku = ShizukuSnapshot(installed = true, running = true, authorized = false, version = 13),
    rootProviderDetected = true,
    rootProbing = false,
)

/** 全部通道未授权的状态。 */
val previewPrivilegeIdle: PrivilegeUiState = PrivilegeUiState()

/**
 * 执行通道状态预览参数提供者。
 *
 * @author Joker.X
 */
class PrivilegeUiStatePreviewParameterProvider : PreviewParameterProvider<PrivilegeUiState> {

    /** Shizuku 已连接、Root 可用与全部未授权三组稳定输入。 */
    override val values: Sequence<PrivilegeUiState>
        get() = sequenceOf(
            previewPrivilegeShizukuConnected,
            previewPrivilegeRootAvailable,
            previewPrivilegeIdle,
        )
}
