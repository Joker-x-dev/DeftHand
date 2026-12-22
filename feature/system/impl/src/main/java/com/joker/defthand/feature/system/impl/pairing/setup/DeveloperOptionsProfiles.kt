package com.joker.defthand.feature.system.impl.pairing.setup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 开发者选项自动引导的起点。 */
internal enum class DeveloperOptionsStart { AboutPhone, DeveloperOptions }

/** 开发者选项自动引导执行的动作。 */
internal enum class DeveloperOptionsAction { TapVersion, EnableSwitch }

/** 无线调试页面的开关布局。 */
internal enum class WirelessSetupLayout { Standard, DetailsSwitch, DeveloperOptionsSwitch }

/**
 * 机型对应的开发者选项引导配置。
 *
 * @param start 引导起点
 * @param intermediateLabels 中间页面标签
 * @param targetLabels 目标项标签
 * @param action 目标项动作
 * @param targetResourceNames 目标项资源名
 * @param maxVersionTaps 版本号最大点击次数
 * @param wirelessLayout 无线调试页面布局
 * @author Joker.X
 */
internal data class DeveloperOptionsProfile(
    val start: DeveloperOptionsStart,
    val intermediateLabels: Set<String> = emptySet(),
    val targetLabels: Set<String>,
    val action: DeveloperOptionsAction,
    val targetResourceNames: Set<String> = emptySet(),
    val maxVersionTaps: Int = 9,
    val wirelessLayout: WirelessSetupLayout = WirelessSetupLayout.DetailsSwitch,
)

/**
 * 按 ROM 与大版本选择开发者选项引导入口。
 *
 * 仅对核对过的大版本提供自动引导，其他版本返回 null 由用户手动操作；
 * 未识别品牌按原生 Android 设置页尝试。
 *
 * @author Joker.X
 */
internal object DeveloperOptionsProfiles {
    private val buildNumberLabels = setOf("Build number", "版本号", "版本號", "版本號碼", "版本編號")

    private val aosp = DeveloperOptionsProfile(
        start = DeveloperOptionsStart.AboutPhone,
        targetLabels = buildNumberLabels,
        action = DeveloperOptionsAction.TapVersion,
        targetResourceNames = setOf("build_number"),
        maxVersionTaps = 7,
        wirelessLayout = WirelessSetupLayout.Standard,
    )

    private val oneUi = aosp.copy(intermediateLabels = setOf("Software information", "软件信息", "軟體資訊", "軟件資訊"))

    private val hyperOs = DeveloperOptionsProfile(
        start = DeveloperOptionsStart.AboutPhone,
        targetLabels = setOf("OS version", "OS版本", "OS 版本"),
        action = DeveloperOptionsAction.TapVersion,
    )

    private val miui = DeveloperOptionsProfile(
        start = DeveloperOptionsStart.AboutPhone,
        targetLabels = setOf("MIUI version", "MIUI版本", "MIUI 版本"),
        action = DeveloperOptionsAction.TapVersion,
    )

    private val colorOs = DeveloperOptionsProfile(
        start = DeveloperOptionsStart.AboutPhone,
        intermediateLabels = setOf("Version", "Version information", "Version info", "版本信息", "版本資訊", "版本資料"),
        targetLabels = buildNumberLabels,
        action = DeveloperOptionsAction.TapVersion,
        targetResourceNames = setOf("build_number"),
    )

    private val magicOs = DeveloperOptionsProfile(
        start = DeveloperOptionsStart.AboutPhone,
        targetLabels = buildNumberLabels,
        action = DeveloperOptionsAction.TapVersion,
        targetResourceNames = setOf("build_number"),
    )

    private val originOs = DeveloperOptionsProfile(
        start = DeveloperOptionsStart.DeveloperOptions,
        targetLabels = setOf("Developer options", "开发者选项", "开发人员选项", "開發者選項", "開發人員選項"),
        action = DeveloperOptionsAction.EnableSwitch,
        targetResourceNames = setOf("development_settings_title"),
    )

    /**
     * 获取当前设备的引导配置。
     *
     * @return 支持的机型返回配置，否则为 null
     * @author Joker.X
     */
    suspend fun forDevice(): DeveloperOptionsProfile? = withContext(Dispatchers.IO) { forProfile(DeviceProfiles.current) }

    /**
     * 按设备字段解析引导配置。
     *
     * @param manufacturer 厂商
     * @param product 产品名
     * @param display 显示版本
     * @param incremental 增量版本
     * @param property 系统属性读取函数
     * @return 支持的机型返回配置，否则为 null
     * @author Joker.X
     */
    internal fun resolve(
        manufacturer: String,
        product: String,
        display: String,
        incremental: String,
        property: (String) -> String?,
    ): DeveloperOptionsProfile? = forProfile(DeviceProfile.resolve(manufacturer, null, product, display, incremental, property))

    /**
     * 按设备档案选择引导配置。
     *
     * @param device 设备档案
     * @return 支持的机型返回配置，否则为 null
     * @author Joker.X
     */
    internal fun forProfile(device: DeviceProfile): DeveloperOptionsProfile? {
        val major = device.skinMajor
        return when (device.family) {
            VendorFamily.Google -> aosp
            VendorFamily.Xiaomi -> when (device.skin) {
                SystemSkin.HyperOS -> hyperOs.takeIf { major.isIn(1..4) }
                SystemSkin.MIUI -> when (major) {
                    12 -> miui.copy(wirelessLayout = WirelessSetupLayout.DeveloperOptionsSwitch)
                    13, 14 -> miui
                    else -> null
                }
                else -> null
            }
            VendorFamily.Oplus -> when (device.skin) {
                SystemSkin.RealmeUI -> when (major) {
                    in 2..6 -> colorOs
                    7 -> colorOs.copy(wirelessLayout = WirelessSetupLayout.DeveloperOptionsSwitch)
                    else -> null
                }
                SystemSkin.ColorOS -> when (major) {
                    in 11..15 -> colorOs
                    16, 17 -> colorOs.copy(wirelessLayout = WirelessSetupLayout.DeveloperOptionsSwitch)
                    else -> null
                }
                else -> null
            }
            VendorFamily.Honor -> magicOs.takeIf { device.skin == SystemSkin.MagicOS && major.isIn(7..11) }
            VendorFamily.Vivo -> originOs.takeIf { device.skin == SystemSkin.OriginOS && major.isIn(1..7) }
            VendorFamily.Samsung -> oneUi
            VendorFamily.Huawei, VendorFamily.Generic -> aosp
        }
    }

    /** 判断可空整数是否位于指定区间。 */
    private fun Int?.isIn(range: IntRange): Boolean = this != null && this in range
}
