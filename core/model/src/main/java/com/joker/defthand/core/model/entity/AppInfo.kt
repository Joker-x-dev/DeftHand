package com.joker.defthand.core.model.entity

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo

/**
 * 应用信息。
 *
 * 规则匹配按包名、版本号与是否为系统应用三个维度决策，其中版本号只在应用更新时变化，
 * 因此 [equals] 以包名与更新时间作为比较依据，避免重建列表时触发无意义重组。
 *
 * @param id 应用包名
 * @param name 应用显示名称
 * @param versionCode 版本号
 * @param versionName 版本名称
 * @param isSystem 是否为系统应用
 * @param mtime 最后更新时间
 * @param hidden 是否为无启动界面的应用，此类应用不展示在应用列表
 * @author Joker.X
 */
data class AppInfo(
    val id: String,
    val name: String,
    val versionCode: Int,
    val versionName: String?,
    val isSystem: Boolean,
    val mtime: Long,
    val hidden: Boolean,
) {
    override fun equals(other: Any?): Boolean {
        if (other !is AppInfo) return false
        return id == other.id && mtime == other.mtime
    }

    override fun hashCode(): Int = 31 * id.hashCode() + mtime.hashCode()
}

/** 是否为系统应用。 */
val ApplicationInfo.isSystemApp: Boolean
    get() = flags and ApplicationInfo.FLAG_SYSTEM != 0 ||
        flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0

/**
 * 读取包信息的版本号。
 *
 * Android 9 起版本号由 `versionCode` 迁移为 `longVersionCode`，规则只使用低 32 位。
 *
 * @return 版本号
 * @author Joker.X
 */
fun PackageInfo.toAppInfoCompat(): Int =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        longVersionCode.toInt()
    } else {
        @Suppress("DEPRECATION")
        versionCode
    }
