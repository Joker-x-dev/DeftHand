package com.joker.defthand.core.automation.privilege

import android.content.Context
import android.os.IUserManager
import android.os.UserManagerHidden
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.model.common.DeviceUser
import priv.kit.core.binder.PrivilegeBinderWrapper

/**
 * 特权用户管理器。
 *
 * 查询设备上的其他用户，用于把其他用户下安装的应用一并纳入规则匹配与展示。
 *
 * @author Joker.X
 */
class CompatUserManager {

    private val manager = UserManagerHidden(
        AppRuntimeContext.application,
        IUserManager.Stub.asInterface(
            requireNotNull(PrivilegeBinderWrapper.fromSystemService(Context.USER_SERVICE)) {
                "无法获取 user 系统服务"
            },
        ),
    )

    /**
     * 查询设备上的用户。
     *
     * @param excludeDying 是否排除正在销毁的用户
     * @return 用户列表
     * @author Joker.X
     */
    fun getUsers(excludeDying: Boolean = true): List<DeviceUser> =
        manager.getUsers(excludeDying).map { DeviceUser(id = it.id, name = it.name) }
}
