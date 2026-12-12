package com.joker.defthand.core.automation.privilege

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import priv.kit.core.Privilege

/**
 * 特权权限入口。
 *
 * 把 priv-kit 的权限查询与授权包一层，便于特权上下文以外的代码复用，
 * 也便于在无特权服务时安全降级。
 *
 * @author Joker.X
 */
object PrivilegePermissionGate {

    /**
     * 判断当前运行环境是否限制了权限授予。
     *
     * @return 受限时返回 true
     * @author Joker.X
     */
    fun isRestricted(): Boolean = runCatching { Privilege.isPermissionRestricted() }.getOrDefault(true)

    /**
     * 授予应用运行时权限。
     *
     * @param name 权限名
     * @param userId 目标用户
     * @author Joker.X
     */
    fun grantRuntimePermission(name: String, userId: Int = currentUserId) {
        runCatching {
            Privilege.grantRuntimePermission(AppRuntimeContext.application.packageName, name, userId)
        }
    }

    /**
     * 回收应用运行时权限。
     *
     * @param name 权限名
     * @param userId 目标用户
     * @author Joker.X
     */
    fun revokeRuntimePermission(name: String, userId: Int = currentUserId) {
        runCatching {
            Privilege.revokeRuntimePermission(AppRuntimeContext.application.packageName, name, userId)
        }
    }
}
