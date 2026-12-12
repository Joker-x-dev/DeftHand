package com.joker.defthand.feature.rule.impl.runtime.engine

import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.util.log.AppLogger
import com.joker.defthand.feature.rule.api.model.SYSTEM_UI_APP_ID
import com.joker.defthand.feature.rule.api.model.imeAppId
import com.joker.defthand.feature.rule.api.model.launcherAppId
import com.joker.defthand.feature.rule.api.model.launcherAppIdFlow
import com.joker.defthand.feature.rule.api.model.systemRecentCn

/**
 * 刷新输入法、桌面与系统近期任务组件名。
 *
 * 这些组件在运行期可能被用户切换，需要在使用前重新解析。
 *
 * @author Joker.X
 */
fun updateSystemDefaultAppId() {
    val application = AppRuntimeContext.application
    imeAppId = application.getSecureString(Settings.Secure.DEFAULT_INPUT_METHOD)
        ?.let(ComponentName::unflattenFromString)?.packageName ?: ""
    val launcherCn = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        .resolveActivity(application.packageManager)
    launcherAppId = launcherCn?.packageName.orEmpty()
    launcherAppIdFlow.value = launcherAppId
    val launcherInfo = runCatching {
        application.packageManager.getApplicationInfo(launcherAppId, 0)
    }.getOrNull()
    val launcherIsSystem = launcherInfo?.let {
        it.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
    } == true
    if (launcherIsSystem) {
        systemRecentCn = launcherCn ?: systemRecentCn
    } else {
        systemRecentCn = systemRecentCn.takeIf { it.packageName.isNotEmpty() }
            ?: ComponentName(SYSTEM_UI_APP_ID, "$SYSTEM_UI_APP_ID.recents.RecentsActivity")
    }
    AppLogger.d("系统默认应用已更新", "ime=$imeAppId", "launcher=$launcherAppId")
}

/**
 * 读取系统安全设置字符串。
 *
 * @param name 设置项名称
 * @return 设置值，读取失败时返回 null
 * @author Joker.X
 */
fun android.content.Context.getSecureString(name: String): String? =
    runCatching { Settings.Secure.getString(contentResolver, name) }.getOrNull()
