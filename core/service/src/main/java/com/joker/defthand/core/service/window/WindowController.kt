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
     * @return 系统是否接受启动请求或完成停止请求，不代表窗口已挂载
     * @author Joker.X
     */
    fun sync(enabled: Boolean, clazz: Class<out Service>): Boolean {
        val context = AppRuntimeContext.application
        return runCatching {
            val intent = Intent(context, clazz)
            // 运行期间撤权也需要释放窗口服务，避免隐藏后继续收集事件。
            if (enabled && Settings.canDrawOverlays(context)) {
                context.startForegroundService(intent) != null
            } else {
                context.stopService(intent)
                !enabled
            }
        }.onFailure { AppLogger.d("同步悬浮窗服务失败：${clazz.simpleName}", it) }.getOrDefault(false)
    }
}
