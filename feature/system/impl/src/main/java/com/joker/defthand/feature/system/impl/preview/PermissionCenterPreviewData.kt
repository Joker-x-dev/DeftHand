package com.joker.defthand.feature.system.impl.preview

import androidx.compose.runtime.Immutable
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import com.joker.defthand.core.automation.privilege.PrivilegeUiState
import com.joker.defthand.feature.system.api.preview.previewPrivilegeIdle
import com.joker.defthand.feature.system.api.preview.previewPrivilegeRootAvailable
import com.joker.defthand.feature.system.api.preview.previewPrivilegeShizukuConnected
import com.joker.defthand.feature.system.impl.model.LocalNetworkAccess
import com.joker.defthand.feature.system.impl.model.LocationAccess
import com.joker.defthand.feature.system.impl.model.PermissionCenterSnapshot

/**
 * 权限中心页面预览输入。
 *
 * @param privilege 执行通道状态
 * @param snapshot 权限检测结果
 * @author Joker.X
 */
@Immutable
internal data class PermissionCenterPreviewState(
    val privilege: PrivilegeUiState,
    val snapshot: PermissionCenterSnapshot,
)

/** 全部权限已授权的检测结果。 */
internal val previewSnapshotAllGranted: PermissionCenterSnapshot = PermissionCenterSnapshot(
    appListGranted = true,
    overlayGranted = true,
    notifyGranted = true,
    backgroundRunningGranted = true,
    localNetwork = LocalNetworkAccess.GRANTED,
    calendarReadGranted = true,
    calendarWriteGranted = true,
    dndGranted = true,
    location = LocationAccess.AVAILABLE,
    notificationListenerGranted = true,
    usageAccessGranted = true,
)

/** 全部权限未授权的检测结果。 */
internal val previewSnapshotAllMissing: PermissionCenterSnapshot = PermissionCenterSnapshot()

/** 部分授权的检测结果：悬浮窗、通知与日历已就绪，位置仅前台可用。 */
internal val previewSnapshotPartiallyGranted: PermissionCenterSnapshot = PermissionCenterSnapshot(
    overlayGranted = true,
    notifyGranted = true,
    calendarReadGranted = true,
    calendarWriteGranted = true,
    location = LocationAccess.FOREGROUND_ONLY,
)

/**
 * 权限中心页面预览参数提供者。
 *
 * 覆盖全部就绪、全部未授权与部分授权三种组合，用于检查两类分组、四种状态文案与禁用状态。
 *
 * @author Joker.X
 */
internal class PermissionCenterPreviewParameterProvider :
    PreviewParameterProvider<PermissionCenterPreviewState> {

    /** 全部就绪、全部未授权与部分授权三组稳定输入。 */
    override val values: Sequence<PermissionCenterPreviewState>
        get() = sequenceOf(
            PermissionCenterPreviewState(
                privilege = previewPrivilegeShizukuConnected,
                snapshot = previewSnapshotAllGranted,
            ),
            PermissionCenterPreviewState(
                privilege = previewPrivilegeIdle,
                snapshot = previewSnapshotAllMissing,
            ),
            PermissionCenterPreviewState(
                privilege = previewPrivilegeRootAvailable,
                snapshot = previewSnapshotPartiallyGranted,
            ),
        )
}
