package com.joker.defthand.feature.system.impl.pairing

import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * 系统设置应用的查询工具。
 *
 * @author Joker.X
 */
internal object SystemPickers {
    /**
     * 解析当前系统设置应用的包名。
     *
     * @param pm 包管理器
     * @return 系统设置包名，无法解析时为 null
     * @author Joker.X
     */
    fun settingsPackage(pm: PackageManager): String? =
        pm.resolveActivity(Intent(Settings.ACTION_SETTINGS), 0)?.activityInfo?.packageName

    /**
     * 仅解析系统应用中的 Activity。
     *
     * @param pm 包管理器
     * @param intent 目标意图
     * @return 系统应用包名，解析失败时为 null
     * @author Joker.X
     */
    fun systemPackage(pm: PackageManager, intent: Intent): String? = runCatching {
        pm.resolveActivity(intent, PackageManager.MATCH_SYSTEM_ONLY or PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }.getOrNull()

    /**
     * 解析并校验开发者选项页面所属的系统设置包。
     *
     * @param pm 包管理器
     * @return 可信的系统设置包名，解析失败时为 null
     * @author Joker.X
     */
    fun trustedSettingsPackage(pm: PackageManager): String? {
        val settings = settingsPackage(pm) ?: return null
        val developerOptions = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).setPackage(settings)
        return systemPackage(pm, developerOptions)?.takeIf { it == settings }
    }
}
