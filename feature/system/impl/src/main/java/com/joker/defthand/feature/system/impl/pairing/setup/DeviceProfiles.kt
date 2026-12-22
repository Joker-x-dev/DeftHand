package com.joker.defthand.feature.system.impl.pairing.setup

import android.os.Build
import java.util.concurrent.TimeUnit

/**
 * 本机设备档案。
 *
 * 读取 Build 字段与系统属性识别厂商与系统皮肤，进程内只读取一次。
 *
 * @author Joker.X
 */
internal object DeviceProfiles {
    private const val PROPERTY_TIMEOUT_MS = 500L

    /** 仅按厂商与品牌判断的厂商族，不启动系统属性进程。 */
    val family: VendorFamily by lazy {
        DeviceProfile.family(Build.MANUFACTURER, Build.BRAND, Build.PRODUCT)
    }

    /** 带系统皮肤与版本的完整档案，首次读取会启动 getprop 进程，应在后台线程访问。 */
    val current: DeviceProfile by lazy {
        DeviceProfile.resolve(
            manufacturer = Build.MANUFACTURER,
            brand = Build.BRAND,
            product = Build.PRODUCT,
            display = Build.DISPLAY,
            incremental = Build.VERSION.INCREMENTAL,
            property = ::readProperty,
        )
    }

    /**
     * 读取单个系统属性。
     *
     * @param name 属性名
     * @return 属性值，读取失败或超时返回 null
     * @author Joker.X
     */
    private fun readProperty(name: String): String? = runCatching {
        val process = ProcessBuilder("/system/bin/getprop", name).start()
        try {
            if (!process.waitFor(PROPERTY_TIMEOUT_MS, TimeUnit.MILLISECONDS) || process.exitValue() != 0) {
                return@runCatching null
            }
            process.inputStream.bufferedReader().use { it.readLine() }
        } finally {
            process.destroy()
        }
    }.getOrNull()
}
