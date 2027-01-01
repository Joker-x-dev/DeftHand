package com.joker.defthand.feature.system.impl.model

import com.joker.defthand.feature.system.impl.R
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** Android 8.0，覆盖无本地网络权限分支。 */
private const val SDK_OREO = 26

/** Android 15，覆盖本地网络无需授权的分支。 */
private const val SDK_15 = 35

/** Android 16，覆盖附近 Wi-Fi 设备权限分支。 */
private const val SDK_16 = 36

/** Android 17，覆盖本地网络权限分支。 */
private const val SDK_17 = 37

/**
 * 权限项状态与引导动作测试。
 *
 * 权限中心按检测结果生成八项补充权限项，并按状态与系统版本决定授权引导方式；
 * 映射错误会让页面显示错误状态，或点击后跳到与权限无关的页面。
 *
 * @author Joker.X
 */
class PermissionHealthTest {

    /** 已授权时隐藏引导，位置受限时提示与跳转目标一致。 */
    @Test
    fun locationGuidanceMatchesAccess() {
        val location = PermissionHealthItem(PermissionHealthItemId.LOCATION, PermissionStatus.MISSING)
        assertEquals(location.id.summaryResId, location.guidanceResId)
        assertEquals(R.string.impl_permission_location_background, location.copy(status = PermissionStatus.WARNING).guidanceResId)
        assertEquals(R.string.impl_permission_location_service, location.copy(status = PermissionStatus.DISABLED).guidanceResId)
        assertEquals(null, location.copy(status = PermissionStatus.AVAILABLE).guidanceResId)
    }

    /** 非位置权限出现受限或停用状态时，不显示位置说明也不跳转定位设置。 */
    @Test
    fun nonLocationPermissionsDoNotShowLocationGuidance() {
        PermissionHealthItemId.entries.filter { it != PermissionHealthItemId.LOCATION }.forEach { id ->
            listOf(PermissionStatus.WARNING, PermissionStatus.DISABLED).forEach { status ->
                val item = PermissionHealthItem(id, status)
                assertEquals(null, item.guidanceResId, "权限项 $id 状态 $status")
                assertEquals(PermissionHealthAction.Idle, item.action(SDK_17), "权限项 $id 状态 $status")
            }
        }
    }

    /** 八项补充权限覆盖执行与辅助两组，且每项只出现一次。 */
    @Test
    fun `八项补充权限按分组归位`() {
        val items = PermissionCenterSnapshot().healthItems()

        assertEquals(8, items.size)
        assertEquals(8, items.map { it.id }.distinct().size)
        assertEquals(
            listOf(
                PermissionHealthItemId.CALENDAR_READ,
                PermissionHealthItemId.CALENDAR_WRITE,
                PermissionHealthItemId.DND,
                PermissionHealthItemId.LOCATION,
                PermissionHealthItemId.USAGE_ACCESS,
                PermissionHealthItemId.NOTIFICATION_LISTENER,
            ),
            items.filter { it.id.group == PermissionGroup.EXECUTION }.map { it.id },
        )
        assertEquals(
            listOf(
                PermissionHealthItemId.BACKGROUND_RUNNING,
                PermissionHealthItemId.LOCAL_NETWORK,
            ),
            items.filter { it.id.group == PermissionGroup.AUXILIARY }.map { it.id },
        )
    }

    /** 全部授权时八项补充权限均为已授权。 */
    @Test
    fun `全部授权时八项均为已授权`() {
        val snapshot = PermissionCenterSnapshot(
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

        assertTrue(snapshot.healthItems().all { it.status == PermissionStatus.AVAILABLE })
    }

    /** 全部未授权时八项补充权限均为未授权。 */
    @Test
    fun `全部未授权时八项均为未授权`() {
        assertTrue(
            PermissionCenterSnapshot().healthItems().all { it.status == PermissionStatus.MISSING },
        )
    }

    /** 位置权限按前台受限与系统定位服务关闭分别映射为需处理与未开启。 */
    @Test
    fun `位置状态映射为权限项状态`() {
        val expected = mapOf(
            LocationAccess.DENIED to PermissionStatus.MISSING,
            LocationAccess.FOREGROUND_ONLY to PermissionStatus.WARNING,
            LocationAccess.DISABLED to PermissionStatus.DISABLED,
            LocationAccess.AVAILABLE to PermissionStatus.AVAILABLE,
        )

        expected.forEach { (access, status) ->
            val item = PermissionCenterSnapshot(location = access)
                .healthItems()
                .first { it.id == PermissionHealthItemId.LOCATION }
            assertEquals(status, item.status, "位置状态 $access")
        }
    }

    /** 低版本系统访问局域网无需授权，按已授权展示。 */
    @Test
    fun `本地网络无需授权时按已授权展示`() {
        assertEquals(
            PermissionStatus.AVAILABLE,
            PermissionCenterSnapshot(localNetwork = LocalNetworkAccess.NOT_REQUIRED)
                .healthItems()
                .first { it.id == PermissionHealthItemId.LOCAL_NETWORK }
                .status,
        )
        assertEquals(
            PermissionStatus.MISSING,
            PermissionCenterSnapshot(localNetwork = LocalNetworkAccess.DENIED)
                .healthItems()
                .first { it.id == PermissionHealthItemId.LOCAL_NETWORK }
                .status,
        )
    }

    /** 运行时权限申请列表按权限项与系统版本生成。 */
    @Test
    fun `运行时权限按系统版本申请`() {
        assertEquals(
            listOf(PERMISSION_READ_CALENDAR),
            PermissionHealthItemId.CALENDAR_READ.runtimePermissions(SDK_OREO),
        )
        assertEquals(
            listOf(PERMISSION_FINE_LOCATION, PERMISSION_COARSE_LOCATION),
            PermissionHealthItemId.LOCATION.runtimePermissions(SDK_OREO),
        )
        // Android 16 使用附近 Wi-Fi 设备权限，Android 17 起改用本地网络权限。
        assertEquals(
            listOf(PERMISSION_NEARBY_WIFI_DEVICES),
            PermissionHealthItemId.LOCAL_NETWORK.runtimePermissions(SDK_16),
        )
        assertEquals(
            listOf(PERMISSION_LOCAL_NETWORK),
            PermissionHealthItemId.LOCAL_NETWORK.runtimePermissions(SDK_17),
        )
        // Android 15 及以下访问局域网无需申请权限。
        assertTrue(PermissionHealthItemId.LOCAL_NETWORK.runtimePermissions(SDK_15).isEmpty())
    }

    /** 特殊权限与系统设置项不发起运行时申请。 */
    @Test
    fun `特殊权限项不申请运行时权限`() {
        listOf(
            PermissionHealthItemId.DND,
            PermissionHealthItemId.USAGE_ACCESS,
            PermissionHealthItemId.NOTIFICATION_LISTENER,
            PermissionHealthItemId.BACKGROUND_RUNNING,
        ).forEach { id ->
            assertTrue(id.runtimePermissions(SDK_17).isEmpty(), "权限项 $id 不应申请运行时权限")
        }
    }

    /** 未授权的运行时权限项发起对应系统申请。 */
    @Test
    fun `运行时权限项发起系统申请`() {
        assertEquals(
            PermissionHealthAction.RequestPermissions(
                PermissionHealthItemId.CALENDAR_READ.runtimePermissions(SDK_17),
            ),
            PermissionHealthItem(PermissionHealthItemId.CALENDAR_READ, PermissionStatus.MISSING).action(SDK_17),
        )
        assertEquals(
            PermissionHealthAction.RequestPermissions(
                PermissionHealthItemId.LOCATION.runtimePermissions(SDK_17),
            ),
            PermissionHealthItem(PermissionHealthItemId.LOCATION, PermissionStatus.MISSING).action(SDK_17),
        )
        assertEquals(
            PermissionHealthAction.RequestPermissions(
                PermissionHealthItemId.LOCAL_NETWORK.runtimePermissions(SDK_17),
            ),
            PermissionHealthItem(PermissionHealthItemId.LOCAL_NETWORK, PermissionStatus.MISSING).action(SDK_17),
        )
    }

    /** 未授权的特殊权限项跳转对应系统设置页。 */
    @Test
    fun `特殊权限项跳转系统设置`() {
        val expected = mapOf(
            PermissionHealthItemId.DND to PermissionSettingsTarget.NOTIFICATION_POLICY_ACCESS,
            PermissionHealthItemId.USAGE_ACCESS to PermissionSettingsTarget.USAGE_ACCESS,
            PermissionHealthItemId.NOTIFICATION_LISTENER to PermissionSettingsTarget.NOTIFICATION_LISTENER_ACCESS,
            PermissionHealthItemId.BACKGROUND_RUNNING to PermissionSettingsTarget.BATTERY_OPTIMIZATION,
        )

        expected.forEach { (id, target) ->
            assertEquals(
                PermissionHealthAction.OpenSettings(target),
                PermissionHealthItem(id, PermissionStatus.MISSING).action(SDK_17),
                "权限项 $id",
            )
        }
    }

    /** 位置权限的受限与停用状态跳转各自对应的系统设置页。 */
    @Test
    fun `位置受限状态跳转系统设置`() {
        assertEquals(
            PermissionHealthAction.OpenSettings(PermissionSettingsTarget.APP_DETAILS),
            PermissionHealthItem(PermissionHealthItemId.LOCATION, PermissionStatus.WARNING).action(SDK_17),
        )
        assertEquals(
            PermissionHealthAction.OpenSettings(PermissionSettingsTarget.LOCATION_SOURCE),
            PermissionHealthItem(PermissionHealthItemId.LOCATION, PermissionStatus.DISABLED).action(SDK_17),
        )
    }

    /** 已授权的权限项不再引导。 */
    @Test
    fun `已授权权限项不引导`() {
        PermissionHealthItemId.entries.forEach { id ->
            assertEquals(
                PermissionHealthAction.Idle,
                PermissionHealthItem(id, PermissionStatus.AVAILABLE).action(SDK_17),
                "权限项 $id",
            )
        }
    }

    /** 日历部分授权仅提示并申请缺失的权限。 */
    @Test
    fun calendarActionsFollowIndividualGrants() {
        for (read in listOf(false, true)) {
            for (write in listOf(false, true)) {
                val items = PermissionCenterSnapshot(
                    calendarReadGranted = read,
                    calendarWriteGranted = write,
                ).healthItems().associateBy { it.id }
                assertEquals(
                    if (read) PermissionHealthAction.Idle else PermissionHealthAction.RequestPermissions(listOf(PERMISSION_READ_CALENDAR)),
                    items.getValue(PermissionHealthItemId.CALENDAR_READ).action(SDK_17),
                )
                assertEquals(
                    if (write) PermissionHealthAction.Idle else PermissionHealthAction.RequestPermissions(listOf(PERMISSION_WRITE_CALENDAR)),
                    items.getValue(PermissionHealthItemId.CALENDAR_WRITE).action(SDK_17),
                )
            }
        }
    }

    /** 取消、部分位置授权及日历和无线配对拒绝的引导范围。 */
    @Test
    fun runtimeDenialUsesRequestedCapability() {
        assertEquals(null, deniedRuntimeItem(emptyMap(), SDK_17))
        val approximate = mapOf(PERMISSION_FINE_LOCATION to false, PERMISSION_COARSE_LOCATION to true)
        assertEquals(null, deniedRuntimeItem(approximate, SDK_17))
        for (sdk in listOf(SDK_OREO, SDK_16, SDK_17)) {
            for (item in PermissionHealthItemId.entries) {
                val permissions = item.runtimePermissions(sdk)
                if (permissions.isEmpty()) continue
                assertEquals(item, deniedRuntimeItem(permissions.associateWith { false }, sdk))
                assertEquals(null, deniedRuntimeItem(permissions.associateWith { true }, sdk))
            }
        }
    }

    /** 系统权限名随局域网权限的实际申请方式变化。 */
    @Test
    fun settingsTitleMatchesNetworkPermission() {
        val network = PermissionHealthItemId.LOCAL_NETWORK
        assertEquals(R.string.impl_permission_nearby_devices, network.settingsTitle(SDK_16))
        assertEquals(network.titleResId, network.settingsTitle(SDK_17))
        assertEquals(network.titleResId, network.settingsTitle(SDK_OREO))
    }
}
