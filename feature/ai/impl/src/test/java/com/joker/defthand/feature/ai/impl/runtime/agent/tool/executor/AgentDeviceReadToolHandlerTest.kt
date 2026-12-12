package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 设备读取类执行器测试。
 *
 * 覆盖设备状态、联网信息、应用信息、内存与存储排行、日志查询与当前上下文：
 * 读取失败原因、解析结果结构、敏感标记与分页字段。
 *
 * @author Joker.X
 */
class AgentDeviceReadToolHandlerTest {

    /** 特权命令执行接口假实现。 */
    private val runner = FakeAgentPrivilegeCommandRunner()

    /** 设备能力读取接口假实现。 */
    private val facts = FakeAgentDeviceFacts()

    /** 设备状态执行器。 */
    private val statusHandler = DeviceStatusToolHandler(facts)

    /** 联网信息执行器。 */
    private val networkHandler = NetworkInfoToolHandler(runner, facts)

    /** 应用信息执行器。 */
    private val inspectHandler = InspectAppToolHandler(facts)

    /** 内存排行执行器。 */
    private val memoryHandler = TopMemoryAppsToolHandler(runner)

    /** 存储排行执行器。 */
    private val storageHandler = TopStorageAppsToolHandler(runner)

    /** 日志执行器。 */
    private val logcatHandler = GetLogcatToolHandler(runner)

    /** 当前上下文执行器。 */
    private val contextHandler = GetCurrentContextToolHandler(facts)

    /** 设备状态返回硬件与资源字段。 */
    @Test
    fun `设备状态返回硬件与资源字段`() = runBlocking {
        val result = statusHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertEquals("Example Phone", result.payload["model"].toString().trim('"'))
        assertEquals("80", result.payload["battery_percent"].toString())
        assertEquals("true", result.payload["charging"].toString())
    }

    /** 联网信息在系统遮蔽名称时补齐 Wi-Fi 详情并标记敏感。 */
    @Test
    fun `联网信息补齐 Wi-Fi 详情`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("Wifi is enabled\nSSID: HomeNet, RSSI: -55\n"),
        )
        val result = networkHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertTrue(result.sensitive)
        assertEquals("service wifi status", runner.descriptions()[0])
        assertEquals("HomeNet", result.payload["ssid"].toString().trim('"'))
        assertEquals("-55", result.payload["rssi_dbm"].toString())
        assertEquals("wifi_service", result.payload["wifi_source"].toString().trim('"'))
    }

    /** 联网信息不返回密码字段。 */
    @Test
    fun `联网信息不返回密码`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.channelUnavailable())
        val result = networkHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertTrue(!result.payload.containsKey("password"))
    }

    /** 应用信息返回分页权限。 */
    @Test
    fun `应用信息返回分页权限`() = runBlocking {
        facts.appInspection = AgentAppInspection.Found(
            packageName = "com.example.app",
            versionName = "1.0",
            versionNameTruncated = false,
            versionCode = 1L,
            uid = 10_000,
            enabled = true,
            stopped = false,
            systemApp = false,
            sourcePath = "/data/app/base.apk",
            splitSourcePaths = listOf("/data/app/split.apk"),
            splitPathsTruncated = false,
            firstInstallTimeMillis = 1L,
            lastUpdateTimeMillis = 2L,
            installSource = AgentInstallSource(
                available = true,
                installingPackage = "com.android.vending",
                initiatingPackage = null,
                originatingPackage = null,
                code = null,
            ),
            permissions = listOf(AgentPermission("android.permission.CAMERA", false, true)),
            permissionTotal = 3,
            permissionOffset = 1,
            hasMore = true,
        )
        val result = inspectHandler.execute(
            buildJsonObject {
                put("package_name", "com.example.app")
                put("permission_offset", 1)
                put("permission_limit", 1)
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals("10000", result.payload["uid"].toString())
        assertEquals("1", result.payload["permission_count"].toString())
        assertEquals("2", result.payload["next_permission_offset"].toString())
        assertEquals("true", result.payload["has_more"].toString())
    }

    /** 应用未安装返回参数错误。 */
    @Test
    fun `应用未安装返回参数错误`() = runBlocking {
        facts.appInspection = AgentAppInspection.NotFound
        val result = inspectHandler.execute(buildJsonObject { put("package_name", "com.example.app") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 应用信息读取被系统拒绝返回状态不可用。 */
    @Test
    fun `应用信息读取被拒绝`() = runBlocking {
        facts.appInspection = AgentAppInspection.AccessDenied
        val result = inspectHandler.execute(buildJsonObject { put("package_name", "com.example.app") })
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, result.codeOrNull())
    }

    /** 内存排行解析进程列表并标记敏感。 */
    @Test
    fun `内存排行解析进程列表`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                "PID    RSS NAME\n" +
                    "  1   4068 init\n" +
                    "  2  99999 com.example.big\n",
            ),
        )
        val result = memoryHandler.execute(buildJsonObject { put("limit", 1) })
        assertEquals(null, result.codeOrNull())
        assertTrue(result.sensitive)
        assertEquals("program /system/bin/ps -A -o PID,RSS,NAME", runner.descriptions()[0])
        assertEquals("1", result.payload["count"].toString())
    }

    /** 内存排行无解析结果时返回状态不可用。 */
    @Test
    fun `内存排行无结果时失败`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("PID    RSS NAME\n"))
        val result = memoryHandler.execute(buildJsonObject { put("limit", 5) })
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, result.codeOrNull())
    }

    /** 存储排行解析统计数组并标记敏感。 */
    @Test
    fun `存储排行解析统计数组`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                "Package Names: [\"com.a\",\"com.b\"]\n" +
                    "App Sizes: [10,20]\n" +
                    "App Data Sizes: [1,2]\n" +
                    "Cache Sizes: [5,6]\n",
            ),
        )
        val result = storageHandler.execute(buildJsonObject { put("limit", 2) })
        assertEquals(null, result.codeOrNull())
        assertTrue(result.sensitive)
        assertEquals("program /system/bin/dumpsys diskstats", runner.descriptions()[0])
        val items = result.payload["items"] as JsonArray
        assertEquals("com.b", (items[0] as JsonObject)["package_name"]?.jsonPrimitive?.content)
    }

    /** 存储统计缺失时返回状态不可用。 */
    @Test
    fun `存储统计缺失时失败`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("Package Names: [\"com.a\"]\n"))
        val result = storageHandler.execute(buildJsonObject { put("limit", 2) })
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, result.codeOrNull())
    }

    /** 日志查询结果标记敏感并带样本范围字段。 */
    @Test
    fun `日志查询标记敏感`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                "1.000000001  7  7 I Tag     : hello\n",
            ),
        )
        val result = logcatHandler.execute(buildJsonObject { put("max_lines", 10) })
        assertEquals(null, result.codeOrNull())
        assertTrue(result.sensitive)
        assertEquals("false", result.payload["history_complete"].toString())
        assertEquals("1", result.payload["matched_lines"].toString())
        assertEquals(
            "program /system/bin/logcat -d -v epoch -t 2000 -b default *:V",
            runner.descriptions()[0],
        )
    }

    /** 日志参数非法时不执行命令。 */
    @Test
    fun `日志参数非法时不执行命令`() = runBlocking {
        val result = logcatHandler.execute(buildJsonObject { put("buffer", "system;reboot") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(runner.commands.isEmpty())
    }

    /** 当前上下文返回时间与位置状态并标记敏感。 */
    @Test
    fun `当前上下文返回时间与位置状态`() = runBlocking {
        facts.locationSample = AgentLocationSample.Available(
            latitude = 31.230416,
            longitude = 121.473701,
            accuracyMeters = 15f,
            ageMillis = 60_000L,
        )
        val result = contextHandler.execute(buildJsonObject { })
        assertEquals(null, result.codeOrNull())
        assertTrue(result.sensitive)
        assertEquals("available", result.payload["location"].toString().substringAfter("\"status\":\"").substringBefore('"'))
        assertTrue(result.payload.containsKey("datetime"))
        assertTrue(result.payload.containsKey("timezone"))
    }
}
