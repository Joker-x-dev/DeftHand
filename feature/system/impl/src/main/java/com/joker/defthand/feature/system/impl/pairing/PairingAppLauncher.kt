package com.joker.defthand.feature.system.impl.pairing

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * 配对流程返回应用时的启动入口。
 *
 * 通过包管理器解析应用启动页，避免在配对流程中硬编码主 Activity 类名。
 *
 * @author Joker.X
 */
internal object PairingAppLauncher {

    /**
     * 构造打开应用的启动意图。
     *
     * @param context 上下文
     * @return 启动意图，无法解析时为 null
     * @author Joker.X
     */
    fun launchIntent(context: Context): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /**
     * 打开应用主界面。
     *
     * @param context 上下文
     * @return 启动成功时为 true
     * @author Joker.X
     */
    fun openApp(context: Context): Boolean {
        val intent = launchIntent(context) ?: return false
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /**
     * 构造打开应用的待定意图。
     *
     * @param context 上下文
     * @param requestCode 请求码
     * @return 待定意图，无法解析启动页时为 null
     * @author Joker.X
     */
    fun pendingIntent(context: Context, requestCode: Int): PendingIntent? =
        launchIntent(context)?.let { intent ->
            PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
}
