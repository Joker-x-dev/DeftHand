package com.joker.defthand.feature.system.impl.pairing.setup

import android.content.ContentResolver
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.system.api.R as SystemRes

/**
 * 引导要读取的系统开关，以及跳转到对应设置页的 Intent。
 *
 * 「USB 调试」「无线调试」没有公开的跳转入口，统一进入开发者选项并按原版设置的做法高亮对应行；
 * 不识别该参数的设备会停留在开发者选项顶部。
 *
 * @author Joker.X
 */
internal object DeveloperSettings {
    /** 原版全局设置项，未公开常量，按名称读取。 */
    private const val ADB_WIFI_ENABLED = "adb_wifi_enabled"

    /** 原版开发者选项中「无线调试」一行的 key，用于高亮。 */
    private const val WIRELESS_DEBUGGING_KEY = "toggle_adb_wireless"

    /** 原版开发者选项中「USB 调试」一行的 key。 */
    private const val USB_DEBUGGING_KEY = "enable_adb"

    private const val EXTRA_FRAGMENT_ARG_KEY = ":settings:fragment_args_key"
    private const val EXTRA_SHOW_FRAGMENT_ARGS = ":settings:show_fragment_args"
    private const val EXTRA_SHOW_FRAGMENT = ":settings:show_fragment"
    private const val EXTRA_SHOW_FRAGMENT_TITLE = ":settings:show_fragment_title"
    private const val SETTINGS_PACKAGE = "com.android.settings"
    private const val SETTINGS_SUB_ACTIVITY = "com.android.settings.SubSettings"
    private const val WIRELESS_DEBUGGING_FRAGMENT = "com.android.settings.development.AdbWirelessDebuggingFragment"

    /**
     * 判断开发者选项是否已开启。
     *
     * @param cr 内容解析器
     * @return 开发者选项开启时为 true
     * @author Joker.X
     */
    fun developerOptions(cr: ContentResolver): Boolean =
        Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1

    /**
     * 判断无线调试是否已开启。
     *
     * 从未写入过该项时按关闭处理。
     *
     * @param cr 内容解析器
     * @return 无线调试开启时为 true
     * @author Joker.X
     */
    fun wirelessDebugging(cr: ContentResolver): Boolean = Settings.Global.getInt(cr, ADB_WIFI_ENABLED, 0) == 1

    /**
     * 判断系统是否缺少无线调试能力。
     *
     * 系统始终没有该项设置时视为不支持；华为 EMUI/HarmonyOS 保留该项但移除入口，关闭时同样视为不支持。
     * 读取失败时不下结论，按支持处理。
     *
     * @param cr 内容解析器
     * @return 系统缺少无线调试能力时为 true
     * @author Joker.X
     */
    fun wirelessDebuggingMissing(cr: ContentResolver): Boolean = runCatching {
        val value = Settings.Global.getString(cr, ADB_WIFI_ENABLED)
        value == null || (value != "1" && DeviceProfiles.family == VendorFamily.Huawei)
    }.getOrDefault(false)

    /**
     * 判断 USB 调试是否已开启。
     *
     * @param cr 内容解析器
     * @return USB 调试开启时为 true
     * @author Joker.X
     */
    fun usbDebugging(cr: ContentResolver): Boolean = Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0) == 1

    /**
     * 「关于手机」页 Intent 列表，版本号位于该页或「软件信息」子页。
     *
     * @return 按优先级排列的 Intent 列表
     * @author Joker.X
     */
    fun aboutPhone(): List<Intent> = listOf(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    /**
     * 开发者选项页 Intent 列表。
     *
     * @return 按优先级排列的 Intent 列表
     * @author Joker.X
     */
    fun developerOptionsPage(): List<Intent> = listOf(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    /**
     * 高亮 USB 调试行的开发者选项 Intent 列表。
     *
     * @return 按优先级排列的 Intent 列表
     * @author Joker.X
     */
    fun usbDebuggingPage(): List<Intent> = highlighted(USB_DEBUGGING_KEY)

    /**
     * 高亮无线调试行的开发者选项 Intent 列表。
     *
     * @return 按优先级排列的 Intent 列表
     * @author Joker.X
     */
    fun wirelessDebuggingPage(): List<Intent> = wirelessDebuggingSubPage() + highlighted(WIRELESS_DEBUGGING_KEY)

    /**
     * 直接进入系统「无线调试」子页面。
     *
     * 通过 SubSettings 显式加载无线调试 Fragment，避免停留在开发者选项列表页；
     * 部分厂商在开发者选项列表页不向无障碍服务暴露节点树，显式子页面可绕过该限制。
     *
     * @return 直接进入无线调试子页面的 Intent
     * @author Joker.X
     */
    private fun wirelessDebuggingSubPage(): List<Intent> {
        val title = AppRuntimeContext.application.getString(SystemRes.string.privilege_wireless_debugging_title)
        val intent = Intent(Intent.ACTION_MAIN)
            .setClassName(SETTINGS_PACKAGE, SETTINGS_SUB_ACTIVITY)
            .putExtra(EXTRA_SHOW_FRAGMENT, WIRELESS_DEBUGGING_FRAGMENT)
            .putExtra(EXTRA_SHOW_FRAGMENT_TITLE, title)
        return listOf(intent)
    }

    /**
     * 构造带高亮参数的开发者选项 Intent 列表。
     *
     * @param key 设置项 key
     * @return 按优先级排列的 Intent 列表
     * @author Joker.X
     */
    private fun highlighted(key: String): List<Intent> {
        val highlight = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(EXTRA_FRAGMENT_ARG_KEY, key)
            .putExtra(EXTRA_SHOW_FRAGMENT_ARGS, Bundle().apply { putString(EXTRA_FRAGMENT_ARG_KEY, key) })
        return listOf(highlight) + developerOptionsPage()
    }

}
