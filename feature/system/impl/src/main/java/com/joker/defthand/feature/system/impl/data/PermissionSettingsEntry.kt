package com.joker.defthand.feature.system.impl.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.system.impl.R
import com.joker.defthand.feature.system.impl.model.PermissionHealthItemId
import com.joker.defthand.feature.system.impl.model.settingsTitle
import com.joker.defthand.feature.system.impl.model.PermissionSettingsTarget

/**
 * 权限项对应的系统设置页入口。
 *
 * 专用设置页在部分 ROM 上缺失，跳转失败时回落到应用详情页；回落仍失败时返回 false，
 * 由调用方提示用户手动前往系统设置，避免点击后没有任何反馈。
 *
 * @author Joker.X
 */
internal object PermissionSettingsEntry {

    /**
     * 拒绝授权后提供手动入口，避免系统停止弹出授权框时重复申请。
     *
     * @param context 当前页面上下文
     * @param item 未获授权的功能项
     */
    fun offerAppSettings(context: Context, item: PermissionHealthItemId) {
        val application = context.applicationContext
        AppSnackbar.show(
            message = application.getString(R.string.impl_runtime_denied, application.getString(item.settingsTitle(Build.VERSION.SDK_INT))),
            actionLabel = application.getString(R.string.impl_runtime_open_settings),
            onAction = {
                if (!open(application, PermissionSettingsTarget.APP_DETAILS)) {
                    AppSnackbar.show(R.string.impl_permission_health_settings_unavailable)
                }
            },
        )
    }


    /**
     * 打开目标系统设置页。
     *
     * @param context 上下文
     * @param target 目标系统设置页
     * @return 成功拉起系统页面时返回 true
     * @author Joker.X
     */
    fun open(context: Context, target: PermissionSettingsTarget): Boolean {
        if (launch(context, settingsIntent(context, target))) return true
        if (target == PermissionSettingsTarget.APP_DETAILS) return false
        return launch(context, appDetailsIntent(context))
    }

    /**
     * 构造目标设置页的跳转意图。
     *
     * @param context 上下文
     * @param target 目标系统设置页
     * @return 跳转意图
     * @author Joker.X
     */
    private fun settingsIntent(context: Context, target: PermissionSettingsTarget): Intent =
        when (target) {
            PermissionSettingsTarget.BATTERY_OPTIMIZATION ->
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)

            PermissionSettingsTarget.NOTIFICATION_POLICY_ACCESS ->
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

            PermissionSettingsTarget.USAGE_ACCESS ->
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

            PermissionSettingsTarget.NOTIFICATION_LISTENER_ACCESS ->
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

            PermissionSettingsTarget.LOCATION_SOURCE ->
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)

            PermissionSettingsTarget.APP_DETAILS -> appDetailsIntent(context)
        }

    /**
     * 构造本应用权限详情页的跳转意图。
     *
     * @param context 上下文
     * @return 应用详情页跳转意图
     * @author Joker.X
     */
    private fun appDetailsIntent(context: Context): Intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        "package:${context.packageName}".toUri(),
    )

    /**
     * 拉起系统页面。
     *
     * 应用上下文没有任务栈，统一追加新任务标记。
     *
     * @param context 上下文
     * @param intent 跳转意图
     * @return 成功拉起时返回 true
     * @author Joker.X
     */
    private fun launch(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { error ->
        AppLogger.d("打开系统设置页失败", error)
    }.isSuccess
}
