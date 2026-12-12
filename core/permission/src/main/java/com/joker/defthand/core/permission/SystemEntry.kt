package com.joker.defthand.core.permission

/**
 * 系统能力入口。
 *
 * `core` 无法引用系统模块的路由声明，权限引导页与能力启动器通过本入口跳转，
 * 具体导航动作由应用层在启动时注册。
 *
 * @author Joker.X
 */
object SystemEntry {

    /** 提权服务页跳转动作。 */
    @Volatile
    private var privilegeServiceAction: (() -> Unit)? = null

    /** 权限中心页跳转动作。 */
    @Volatile
    private var permissionCenterAction: (() -> Unit)? = null

    /**
     * 注册系统能力入口。
     *
     * @param toPrivilegeService 提权服务页跳转动作
     * @param toPermissionCenter 权限中心页跳转动作
     * @author Joker.X
     */
    fun register(
        toPrivilegeService: () -> Unit,
        toPermissionCenter: () -> Unit,
    ) {
        privilegeServiceAction = toPrivilegeService
        permissionCenterAction = toPermissionCenter
    }

    /** 跳转提权服务页。 */
    fun toPrivilegeService() {
        privilegeServiceAction?.invoke()
    }

    /** 跳转权限中心页。 */
    fun toPermissionCenter() {
        permissionCenterAction?.invoke()
    }
}
