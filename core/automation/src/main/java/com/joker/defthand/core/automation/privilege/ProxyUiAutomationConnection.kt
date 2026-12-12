package com.joker.defthand.core.automation.privilege

import android.accessibilityservice.IAccessibilityServiceClient
import android.app.IUiAutomationConnection
import android.os.Process
import android.os.RemoteException
import priv.kit.core.Privilege
import priv.kit.core.PrivilegeServerInfo

/**
 * UiAutomation 连接代理。
 *
 * `UiAutomation` 在连接与断开时会回调本连接对象；本对象把这些回调转成对系统无障碍服务的
 * 注册与注销，并保存/恢复初始旋转状态。
 *
 * @param serverInfo 特权服务连接信息
 * @param onRegister 注册 UiTestAutomation 服务
 * @param onUnregister 注销 UiTestAutomation 服务
 * @param isRotationFrozen 查询旋转是否已冻结
 * @param getDefaultDisplayRotation 读取当前旋转方向
 * @param freezeRotation 冻结旋转
 * @param thawRotation 解冻旋转
 * @author Joker.X
 */
class ProxyUiAutomationConnection(
    private val serverInfo: PrivilegeServerInfo,
    private val onRegister: (
        owner: android.os.IBinder,
        client: IAccessibilityServiceClient,
        userId: Int,
        flags: Int,
    ) -> Unit,
    private val onUnregister: (client: IAccessibilityServiceClient) -> Unit,
    private val isRotationFrozen: () -> Boolean,
    private val getDefaultDisplayRotation: () -> Int,
    private val freezeRotation: (rotation: Int, caller: String) -> Unit,
    private val thawRotation: (caller: String) -> Unit,
) : IUiAutomationConnection.Stub() {

    companion object {
        private const val INITIAL_FROZEN_ROTATION_UNSPECIFIED = -1
    }

    private val lock = Any()
    private val lifecycleBinder = serverInfo.lifecycleBinder
    private var client: IAccessibilityServiceClient? = null
    private var initialFrozenRotation = INITIAL_FROZEN_ROTATION_UNSPECIFIED
    private var isShutdown = false
    private var owningUid = 0

    override fun connect(client: IAccessibilityServiceClient?, flags: Int) {
        if (client == null) {
            throw IllegalArgumentException("client 不能为空")
        }
        synchronized(lock) {
            throwIfShutdownLocked()
            if (isConnectedLocked()) {
                throw IllegalStateException("已经连接")
            }
            owningUid = serverInfo.uid
            registerUiTestAutomationServiceLocked(client, currentUserId, flags)
            storeRotationStateLocked()
        }
    }

    override fun disconnect() {
        synchronized(lock) {
            throwIfShutdownLocked()
            if (!isConnectedLocked()) {
                throw IllegalStateException("尚未连接")
            }
            try {
                if (Privilege.pingServer()) {
                    throwIfCalledByNotTrustedUidLocked()
                    unregisterUiTestAutomationServiceLocked()
                    restoreRotationStateLocked()
                }
            } finally {
                owningUid = -1
                client = null
            }
        }
    }

    override fun shutdown() {
        synchronized(lock) {
            if (isConnectedLocked()) {
                throwIfCalledByNotTrustedUidLocked()
            }
            throwIfShutdownLocked()
            isShutdown = true
            if (isConnectedLocked()) {
                disconnect()
            }
        }
    }

    /**
     * 注册 UiTestAutomation 服务并记录客户端。
     *
     * @param client 无障碍事件客户端
     * @param userId 目标用户
     * @param flags 连接标志
     * @author Joker.X
     */
    private fun registerUiTestAutomationServiceLocked(
        client: IAccessibilityServiceClient,
        userId: Int,
        flags: Int,
    ) {
        try {
            onRegister(lifecycleBinder, client, userId, flags)
            this.client = client
        } catch (e: RemoteException) {
            throw IllegalStateException("注册 UiTestAutomation 服务失败：user=$userId", e)
        }
    }

    /** 注销 UiTestAutomation 服务。 */
    private fun unregisterUiTestAutomationServiceLocked() {
        onUnregister(requireNotNull(client))
    }

    /** 保存初始旋转状态。 */
    private fun storeRotationStateLocked() {
        try {
            if (isRotationFrozen()) {
                initialFrozenRotation = getDefaultDisplayRotation()
            }
        } catch (_: RemoteException) {
        }
    }

    /** 恢复初始旋转状态。 */
    private fun restoreRotationStateLocked() {
        try {
            val caller = "UiAutomationConnection#restoreRotationStateLocked"
            if (initialFrozenRotation != INITIAL_FROZEN_ROTATION_UNSPECIFIED) {
                freezeRotation(initialFrozenRotation, caller)
            } else {
                thawRotation(caller)
            }
        } catch (_: RemoteException) {
        }
    }

    /** 已关闭时抛出异常。 */
    private fun throwIfShutdownLocked() {
        if (isShutdown) {
            throw IllegalStateException("连接已关闭")
        }
    }

    /** 是否已连接。 */
    private fun isConnectedLocked(): Boolean = client != null

    /** 调用方不可信时抛出异常。 */
    private fun throwIfCalledByNotTrustedUidLocked() {
        val callingUid = serverInfo.uid
        if (callingUid != owningUid && owningUid != Process.SYSTEM_UID && callingUid != 0) {
            throw SecurityException("调用方 UID 不可信")
        }
    }
}
