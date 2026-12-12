package com.joker.defthand.core.service.window

import android.app.Service
import android.content.Intent
import android.provider.Settings
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger

/**
 * 悬浮窗服务开关控制器。
 *
 * 开启前校验悬浮窗权限，缺失时不启动，由页面引导用户到系统设置授权；
 * 关闭时直接停止服务，位置等状态已在运行期持久化。
 *
 * @author Joker.X
 */
object WindowController {

    /**
     * 按开关同步悬浮窗服务。
     *
     * @param enabled 是否启用
     * @param clazz 悬浮窗服务类
     * @author Joker.X
     */
    fun sync(enabled: Boolean, clazz: Class<out Service>) {
        val context = AppRuntimeContext.application
        runCatching {
            if (enabled) {
                if (Settings.canDrawOverlays(context)) {
                    context.startForegroundService(Intent(context, clazz))
                } else {
                    AppLogger.d("未授予悬浮窗权限，暂不启动 ${clazz.simpleName}")
                }
            } else {
                context.stopService(Intent(context, clazz))
            }
        }.onFailure { AppLogger.d("同步悬浮窗服务失败：${clazz.simpleName}", it) }
    }
}
