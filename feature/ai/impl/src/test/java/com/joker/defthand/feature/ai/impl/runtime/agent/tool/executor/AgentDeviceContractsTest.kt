package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 设备类工具契约测试。
 *
 * 覆盖设置键与包名白名单、越权键名拒绝、各开关命令构造、显示与勿扰命令构造、
 * 日志查询参数校验以及进程与存储统计解析，确认模型输入只能落在已校验的参数位。
 *
 * @author Joker.X
 */
class AgentDeviceContractsTest {

    /** 合法的设置键通过格式校验。 */
    @Test
    fun `合法设置键通过校验`() {
        listOf("screen_brightness", "user_setup_complete_2", "a.b-c:d", "A1_2").forEach { key ->
            assertNull(AgentSettingContract.formatRejectionReason(key), key)
        }
    }

    /** 命令拼接与选项注入形态的键名被拒绝。 */
    @Test
    fun `命令拼接形态的键名被拒绝`() {
        listOf(
            "screen_brightness;reboot",
            "screen_brightness && reboot",
            "-w",
            "key with space",
            "key'quote",
            "key\nput",
            "",
        ).forEach { key ->
            assertTrue(
                AgentSettingContract.formatRejectionReason(key) != null,
                "应拒绝键名：" + key,
            )
        }
    }

    /** 受保护键允许读取但拒绝写入。 */
    @Test
    fun `受保护键允许读取拒绝写入`() {
        assertNull(AgentSettingContract.formatRejectionReason("adb_enabled"))
        assertTrue(AgentSettingContract.writeRejectionReason("adb_enabled") != null)
        assertTrue(AgentSettingContract.writeRejectionReason("ADB_WIFI_ENABLED") != null)
        assertTrue(AgentSettingContract.writeRejectionReason("device_policy_managed") != null)
        assertTrue(AgentSettingContract.writeRejectionReason("enabled_accessibility_services") != null)
        assertNull(AgentSettingContract.writeRejectionReason("screen_brightness"))
    }

    /** 超长设置值被拒绝。 */
    @Test
    fun `超长设置值被拒绝`() {
        assertNull(AgentSettingContract.valueRejectionReason("x".repeat(2_000)))
        assertTrue(AgentSettingContract.valueRejectionReason("x".repeat(2_001)) != null)
    }

    /** 设置读写命令的参数顺序固定。 */
    @Test
    fun `设置命令参数顺序固定`() {
        val read = AgentSettingContract.readCommand(AgentSettingNamespace.SECURE, "mock_key", 10)
        assertEquals("service settings get --user 10 secure mock_key", read.describe())
        val write = AgentSettingContract.writeCommand(
            namespace = AgentSettingNamespace.GLOBAL,
            key = "sample_key",
            value = "a b; reboot",
            userId = 0,
        )
        assertEquals("service settings put --user 0 global sample_key a b; reboot", write.describe())
        // 含空格与分号的值仍只占一个参数位，不会被拆成多条命令。
        assertEquals(6, write.arguments.size)
        assertEquals("a b; reboot", write.arguments.last())
    }

    /** 设置读取结果解析。 */
    @Test
    fun `设置读取结果解析`() {
        assertEquals("42", AgentSettingContract.parseValue(output("42\n")))
        assertEquals("", AgentSettingContract.parseValue(output("\n")))
        assertNull(AgentSettingContract.parseValue(output("null\n")))
        assertNull(AgentSettingContract.parseValue(output("42\n", truncated = true)))
    }

    /** 每个开关都有固定的写入与读取命令。 */
    @Test
    fun `开关命令构造固定`() {
        val wifi = requireNotNull(AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.WIFI, false, 0))
        assertEquals("service wifi set-wifi-enabled disabled", wifi.write.describe())
        assertEquals("service wifi status", wifi.read.describe())

        val airplane = requireNotNull(
            AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.AIRPLANE_MODE, true, 0),
        )
        assertEquals("service connectivity airplane-mode enable", airplane.write.describe())

        val location = requireNotNull(
            AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.LOCATION, false, 10),
        )
        assertEquals(
            "service location set-location-enabled false --user 10",
            location.write.describe(),
        )
        assertEquals(
            "service location is-location-enabled --user 10",
            location.read.describe(),
        )

        val power = requireNotNull(
            AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.BATTERY_SAVER, true, 0),
        )
        assertEquals("service power set-mode 1", power.write.describe())
        assertEquals("service settings get --user 0 global low_power", power.read.describe())

        val darkMode = requireNotNull(
            AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.DARK_MODE, true, 0),
        )
        assertEquals("service uimode night yes", darkMode.write.describe())
        assertEquals("service uimode night", darkMode.read.describe())

        val rotate = requireNotNull(
            AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.AUTO_ROTATE, false, 0),
        )
        assertEquals(
            "service settings put --user 0 system accelerometer_rotation 0",
            rotate.write.describe(),
        )

        val mobileData = requireNotNull(
            AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.MOBILE_DATA, true, 0),
        )
        assertEquals("program /system/bin/svc data enable", mobileData.write.describe())

        val bluetooth = requireNotNull(
            AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.BLUETOOTH, false, 0),
        )
        assertEquals("service bluetooth_manager disable", bluetooth.write.describe())
        assertEquals("program /system/bin/dumpsys bluetooth_manager", bluetooth.read.describe())
    }

    /** NFC 没有可用的命令接口。 */
    @Test
    fun `NFC 没有命令接口`() {
        assertNull(AgentDeviceToggleContract.commandsFor(AgentDeviceToggle.NFC, true, 0))
        assertNull(AgentDeviceToggleContract.readCommand(AgentDeviceToggle.NFC, 0))
    }

    /** 开关状态解析覆盖各系统输出格式。 */
    @Test
    fun `开关状态解析`() {
        assertEquals(
            true,
            AgentDeviceToggleContract.parseState(AgentDeviceToggle.WIFI, output("Wifi is enabled")),
        )
        assertEquals(
            false,
            AgentDeviceToggleContract.parseState(AgentDeviceToggle.WIFI, output("Wifi is disabled")),
        )
        assertEquals(
            true,
            AgentDeviceToggleContract.parseState(
                AgentDeviceToggle.BLUETOOTH,
                output("Bluetooth Status:\n  State:         ON\n  Address: x"),
            ),
        )
        assertEquals(
            false,
            AgentDeviceToggleContract.parseState(
                AgentDeviceToggle.BLUETOOTH,
                output("Bluetooth Status:\n  State:         OFF\n"),
            ),
        )
        assertNull(
            AgentDeviceToggleContract.parseState(
                AgentDeviceToggle.BLUETOOTH,
                output("Bluetooth Status:\n  State:         TURNING_ON\n"),
            ),
        )
        assertEquals(
            false,
            AgentDeviceToggleContract.parseState(AgentDeviceToggle.AIRPLANE_MODE, output("0\n")),
        )
        assertEquals(
            true,
            AgentDeviceToggleContract.parseState(AgentDeviceToggle.AUTO_BRIGHTNESS, output("1\n")),
        )
        assertEquals(
            false,
            AgentDeviceToggleContract.parseState(AgentDeviceToggle.DARK_MODE, output("Night mode: no")),
        )
        assertNull(
            AgentDeviceToggleContract.parseState(AgentDeviceToggle.NIGHT_LIGHT, output("null\n")),
        )
    }

    /** 显示与勿扰命令构造固定。 */
    @Test
    fun `显示与勿扰命令构造固定`() {
        assertEquals(
            "service display get-brightness --unit percentage",
            AgentDisplayContract.brightnessReadCommand().describe(),
        )
        assertEquals(
            "service display set-brightness 55 --unit percentage",
            AgentDisplayContract.brightnessWriteCommand(55).describe(),
        )
        assertEquals(
            "service settings put --user 0 system screen_off_timeout 30000",
            AgentDisplayContract.screenTimeoutWriteCommand(30, 0).describe(),
        )
        assertEquals(
            "service notification set_dnd priority",
            AgentDisplayContract.doNotDisturbWriteCommand(AgentDoNotDisturbMode.PRIORITY).describe(),
        )
        assertEquals(
            "service settings get --user 0 global zen_mode",
            AgentDisplayContract.doNotDisturbReadCommand(0).describe(),
        )
        assertEquals(0, AgentDisplayContract.zenModeOf(AgentDoNotDisturbMode.OFF))
        assertEquals(1, AgentDisplayContract.zenModeOf(AgentDoNotDisturbMode.PRIORITY))
        assertEquals(2, AgentDisplayContract.zenModeOf(AgentDoNotDisturbMode.SILENT))
        assertEquals(3, AgentDisplayContract.zenModeOf(AgentDoNotDisturbMode.ALARMS))
    }

    /** 亮度与息屏时间解析。 */
    @Test
    fun `亮度与息屏时间解析`() {
        assertEquals(55.4, AgentDisplayContract.parseBrightnessPercent(output("55.4\n")))
        assertNull(AgentDisplayContract.parseBrightnessPercent(output("abc")))
        assertNull(AgentDisplayContract.parseBrightnessPercent(output("101")))
        assertEquals(30_000L, AgentDisplayContract.parseScreenTimeoutMillis(output("30000\n")))
        assertNull(AgentDisplayContract.parseScreenTimeoutMillis(output("0")))
    }

    /** 应用包名与状态解析。 */
    @Test
    fun `应用包名与状态解析`() {
        assertNull(AgentPackagePolicy.formatRejectionReason("com.example.app"))
        assertTrue(AgentPackagePolicy.formatRejectionReason("bad name") != null)
        assertTrue(AgentPackagePolicy.formatRejectionReason("com..app") != null)
        assertTrue(AgentPackagePolicy.formatRejectionReason("com.example;reboot") != null)
        assertNull(AgentPackagePolicy.formatRejectionReason("android"))
        assertTrue(AgentPackagePolicy.rejectionReason("android") != null)
        val dump = output(
            "Packages:\n" +
                "  User 0: ceDataInode=1 installed=true stopped=true notLaunched=false enabled=2\n" +
                "    User 0: installed=true stopped=false enabled=0\n",
        )
        val state = requireNotNull(AgentAppStateContract.parseState(dump, 0))
        assertEquals(true, state.stopped)
        assertEquals(2, state.enabledState)
        assertTrue(
            AgentAppStateContract.satisfied(AgentAppStateAction.FORCE_STOP, state),
        )
        assertTrue(
            AgentAppStateContract.satisfied(AgentAppStateAction.FREEZE, state),
        )
    }

    /** 应用状态写入命令固定。 */
    @Test
    fun `应用状态写入命令固定`() {
        assertEquals(
            "service activity force-stop --user 0 com.example.app",
            AgentAppStateContract.writeCommand(
                AgentAppStateAction.FORCE_STOP,
                "com.example.app",
                0,
            ).describe(),
        )
        assertEquals(
            "service package disable-user --user 10 com.example.app",
            AgentAppStateContract.writeCommand(
                AgentAppStateAction.FREEZE,
                "com.example.app",
                10,
            ).describe(),
        )
        assertEquals(
            "service package enable --user 0 com.example.app",
            AgentAppStateContract.writeCommand(
                AgentAppStateAction.UNFREEZE,
                "com.example.app",
                0,
            ).describe(),
        )
    }

    /** 日志参数校验与命令构造。 */
    @Test
    fun `日志参数校验与命令构造`() {
        val valid = AgentLogcatContract.validate(
            query = "",
            maxLines = 200,
            scanLines = 2_000,
            pid = 42,
            tag = "ActivityManager",
            level = "I",
            buffer = "system",
            since = "2026-10-05T08:00:00Z",
        )
        assertTrue(valid is AgentLogcatValidation.Valid)
        val request = (valid as AgentLogcatValidation.Valid).request
        assertEquals(
            "program /system/bin/logcat -d -v epoch -t 2000 -b system --pid=42 " +
                "ActivityManager:I *:S",
            AgentLogcatContract.buildCommand(request).describe(),
        )
        assertTrue(
            AgentLogcatContract.validate(
                query = "",
                maxLines = 200,
                scanLines = 2_000,
                pid = null,
                tag = "bad tag",
                level = "I",
                buffer = "system",
                since = "",
            ) is AgentLogcatValidation.Invalid,
        )
        assertTrue(
            AgentLogcatContract.validate(
                query = "",
                maxLines = 0,
                scanLines = 2_000,
                pid = null,
                tag = "",
                level = "I",
                buffer = "system",
                since = "",
            ) is AgentLogcatValidation.Invalid,
        )
        assertTrue(
            AgentLogcatContract.validate(
                query = "",
                maxLines = 200,
                scanLines = 2_000,
                pid = null,
                tag = "",
                level = "I",
                buffer = "system;reboot",
                since = "",
            ) is AgentLogcatValidation.Invalid,
        )
        assertTrue(
            AgentLogcatContract.validate(
                query = "",
                maxLines = 200,
                scanLines = 2_000,
                pid = null,
                tag = "",
                level = "I",
                buffer = "system",
                since = "yesterday",
            ) is AgentLogcatValidation.Invalid,
        )
    }

    /** 日志查询按条件过滤并限制返回数量。 */
    @Test
    fun `日志查询过滤与裁剪`() {
        val validation = AgentLogcatContract.validate(
            query = "needle",
            maxLines = 2,
            scanLines = 10,
            pid = 7,
            tag = "Tag",
            level = "W",
            buffer = "default",
            since = "",
        )
        val request = (validation as AgentLogcatValidation.Valid).request
        val output = output(
            "1.000000001  7  7 W Tag     : needle one\n" +
                "2.000000001  7  7 W Tag     : needle two\n" +
                "3.000000001  7  7 W Tag     : needle three\n" +
                "4.000000001  7  7 I Tag     : needle four\n" +
                "5.000000001  8  8 W Tag     : needle other pid\n" +
                "6.000000001  7  7 W Other   : needle other tag\n" +
                "7.000000001  7  7 W Tag     : unrelated\n" +
                "not a log line\n",
        )
        val result = AgentLogcatContract.parse(request, output)
        assertEquals(2, result.lines.size)
        assertTrue(result.lines.first().contains("needle two"))
        assertTrue(result.lines.last().contains("needle three"))
        assertTrue(result.hasMore)
        assertEquals(1, result.unparsedLines)
        assertEquals(7, result.scannedLines)
    }

    /** 进程列表解析按内存倒序并裁剪。 */
    @Test
    fun `进程列表解析`() {
        val output = output(
            "PID    RSS NAME\n" +
                "  1   4068 init\n" +
                "  2  99999 com.example.big\n" +
                "  3  12345 com.example.small\n",
        )
        val items = AgentProcessUsageContract.parse(output, 2)
        assertEquals(2, items.size)
        assertEquals("com.example.big", items[0].process)
        assertEquals(99_999L * 1_024L, items[0].rssBytes)
        assertEquals(3, items[1].pid)
    }

    /** 存储统计解析要求四个数组等长。 */
    @Test
    fun `存储统计解析`() {
        val output = output(
            "App Size: 1\n" +
                "Package Names: [\"com.a\",\"com.b\"]\n" +
                "App Sizes: [10,20]\n" +
                "App Data Sizes: [1,2]\n" +
                "Cache Sizes: [5,6]\n",
        )
        val items = requireNotNull(AgentStorageUsageContract.parse(output, 2))
        assertEquals("com.b", items[0].packageName)
        assertEquals(28L, items[0].totalBytes)
        val mismatch = output(
            "Package Names: [\"com.a\",\"com.b\"]\n" +
                "App Sizes: [10]\n" +
                "App Data Sizes: [1,2]\n" +
                "Cache Sizes: [5,6]\n",
        )
        assertNull(AgentStorageUsageContract.parse(mismatch, 2))
    }

    /**
     * 构造命令输出。
     *
     * @param text 标准输出
     * @param truncated 是否截断
     * @return 命令输出
     * @author Joker.X
     */
    private fun output(text: String, truncated: Boolean = false): AgentPrivilegeOutput =
        AgentPrivilegeOutput(exitCode = 0, stdout = text, stderr = "", truncated = truncated)
}
