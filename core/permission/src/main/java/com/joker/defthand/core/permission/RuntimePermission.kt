package com.joker.defthand.core.permission

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.annotation.StringRes
import com.hjq.permissions.XXPermissions
import com.hjq.permissions.permission.PermissionLists
import com.hjq.permissions.permission.base.IPermission
import com.joker.defthand.core.permission.R
import com.joker.defthand.core.state.AppSnackbar

/**
 * 运行时权限申请的统一样板。
 *
 * 所有 Android 运行时权限申请都经过本对象：解析 Activity、发起申请、按结果给出提示，
 * 被永久拒绝时跳转应用权限设置。业务侧只表达「要什么权限」和「结果怎么用」，
 * 不重复写 XXPermissions 调用与失败提示。
 *
 * 具备状态流的执行类能力（无障碍、高级权限、悬浮窗、通知开关）不走这里，
 * 统一由 [CapabilityState] 判定、[CapabilityLauncher] 引导。
 *
 * @author Joker.X
 */
object RuntimePermission {

    /**
     * 申请一组运行时权限。
     *
     * @param context Activity 或可解析到 Activity 的上下文
     * @param permissions 待申请的权限集合
     * @param nameResId 权限中文名称资源，仅用于失败提示
     * @param onResult 申请结果回调：全部授权为 true，否则为 false
     * @author Joker.X
     */
    fun request(
        context: Context,
        permissions: Array<IPermission>,
        @StringRes nameResId: Int,
        onResult: (Boolean) -> Unit,
    ) {
        val activity = context.findActivity()
        if (activity == null) {
            AppSnackbar.show(R.string.permission_runtime_no_activity)
            onResult(false)
            return
        }
        val builder = XXPermissions.with(activity)
        permissions.forEach { builder.permission(it) }
        builder.request { _, deniedList ->
            if (deniedList.isEmpty()) {
                onResult(true)
                return@request
            }
            val name = activity.getString(nameResId)
            if (XXPermissions.isDoNotAskAgainPermissions(activity, deniedList)) {
                // 用户勾选「不再询问」后框架无法再弹窗，提示并跳转应用权限设置。
                AppSnackbar.show(
                    activity.getString(R.string.permission_runtime_denied_forever, name),
                )
                XXPermissions.startPermissionActivity(activity, *permissions)
            } else {
                AppSnackbar.show(activity.getString(R.string.permission_runtime_denied, name))
            }
            onResult(false)
        }
    }

    /**
     * 申请通知权限。
     *
     * Android 13 以下该权限默认授予，申请会直接回调成功。
     *
     * @param context Activity 或可解析到 Activity 的上下文
     * @param onResult 申请结果回调
     * @author Joker.X
     */
    fun requestNotification(context: Context, onResult: (Boolean) -> Unit = {}) {
        request(
            context = context,
            permissions = arrayOf(PermissionLists.getPostNotificationsPermission()),
            nameResId = R.string.permission_runtime_name_notification,
            onResult = onResult,
        )
    }

    /**
     * 申请应用列表权限。
     *
     * 部分 ROM 在缺失该权限时只返回极少量已安装应用，需要读取应用列表的功能应先申请。
     *
     * @param context Activity 或可解析到 Activity 的上下文
     * @param onResult 申请结果回调
     * @author Joker.X
     */
    fun requestInstalledApps(context: Context, onResult: (Boolean) -> Unit = {}) {
        request(
            context = context,
            permissions = arrayOf(PermissionLists.getGetInstalledAppsPermission()),
            nameResId = R.string.permission_runtime_name_app_list,
            onResult = onResult,
        )
    }

    /**
     * 沿 ContextWrapper 链查找承载申请的 Activity。
     *
     * @return Activity 实例；接收者上下文链中不存在 Activity 时返回 null
     * @author Joker.X
     */
    private fun Context.findActivity(): Activity? {
        var current: Context = this
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }
}
