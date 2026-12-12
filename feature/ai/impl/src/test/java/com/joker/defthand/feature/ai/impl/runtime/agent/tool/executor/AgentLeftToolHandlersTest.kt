package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.runtime.skill.SkillGitHubDiscovery
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillGitHubTransport
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillHttpResponse
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillPackageInstaller
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.skill.SkillArchiveDownloader
import com.joker.defthand.feature.ai.impl.runtime.voice.bool

/**
 * 补齐的 14 个工具执行器测试。
 *
 * 每个执行器至少覆盖三条路径：参数校验或参数边界、能力缺失分支、以及用假数据源验证的成功路径。
 * 测试不接触真实设备、真实特权通道与网络。
 *
 * @author Joker.X
 */
class AgentLeftToolHandlersTest {

    /** 特权命令执行接口假实现。 */
    private val runner = FakeAgentPrivilegeCommandRunner()

    /** 设备能力读取接口假实现。 */
    private val facts = FakeAgentDeviceFacts()

    /** 应用控制器假实现。 */
    private val appController = FakeAgentAppController()

    /** 小窗会话假实现。 */
    private val handover = FakeDisplayHandover()

    /** 构建空参数。 */
    private fun empty(): JsonObject = buildJsonObject { }

    /** 读取失败原因码。 */
    private fun AgentToolOutcome.code(): String? = codeOrNull()

    /** 读取字符串字段。 */
    private fun AgentToolOutcome.text(key: String): String? =
        (payload[key] as? kotlinx.serialization.json.JsonPrimitive)?.jsonPrimitive?.content

    /** 读取任意字段的 JSON 文本。 */
    private fun AgentToolOutcome.raw(key: String): String =
        payload[key]?.toString().orEmpty()

    /** 读取布尔字段。 */
    private fun AgentToolOutcome.bool(key: String): Boolean? =
        (payload[key] as? kotlinx.serialization.json.JsonPrimitive)?.jsonPrimitive?.content?.toBoolean()

    // ---------------------------------------------------------------- 热点

    /** 存在软热点接口时判定热点开启。 */
    @Test
    fun `热点开启时接口存在`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("ap0\nwlan0\nlo\n"))
        val outcome = GetHotspotToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertTrue(outcome.bool("enabled") == true)
        assertEquals("ap0", outcome.text("interface"))
    }

    /** 没有软热点接口时判定热点关闭。 */
    @Test
    fun `热点关闭时接口不存在`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("wlan0\neth0\nlo\n"))
        val outcome = GetHotspotToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertFalse(outcome.bool("enabled") == true)
    }

    /** 特权通道不可用时返回权限原因码。 */
    @Test
    fun `热点查询缺少特权通道`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.channelUnavailable())
        val outcome = GetHotspotToolHandler(runner).execute(empty())
        assertEquals(AgentToolErrorCodes.PRIVILEGE_UNAVAILABLE, outcome.code())
    }

    /** 系统没有热点切换接口时明确失败且不假装成功。 */
    @Test
    fun `设置热点返回设备不支持`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                output = "",
                exitCode = 1,
                stderr = "No shell command implementation.",
            ),
        )
        val outcome = SetHotspotToolHandler(runner).execute(
            buildJsonObject { put("enabled", true) },
        )
        assertEquals(AgentToolErrorCodes.DEVICE_UNSUPPORTED, outcome.code())
        assertEquals(false, outcome.bool("attempted"))
        assertEquals(false, outcome.bool("verified"))
    }

    /** 缺少 enabled 参数时返回参数错误。 */
    @Test
    fun `设置热点缺少参数`() = runBlocking {
        val outcome = SetHotspotToolHandler(runner).execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, outcome.code())
    }

    // ---------------------------------------------------------------- Wi-Fi 凭据

    /** 解析出 SSID 与明文口令。 */
    @Test
    fun `Wi-Fi 凭据返回口令`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                """
                WifiConfiguration{ SSID: "HomeNet" key="s3cret" }
                WifiConfiguration{ SSID: "Office" psk="****" }
                """.trimIndent(),
            ),
        )
        val outcome = WifiCredentialsToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertTrue(outcome.sensitive)
        assertEquals(2, outcome.intOrNull("count"))
        assertEquals(true, outcome.bool("password_available"))
        assertTrue(outcome.raw("networks").contains("HomeNet"))
    }

    /** 口令被系统遮蔽时不返回占位符。 */
    @Test
    fun `Wi-Fi 凭据被遮蔽时标记`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                "WifiConfiguration{ SSID: \"Office\" psk=\"****\" }",
            ),
        )
        val outcome = WifiCredentialsToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertFalse(outcome.bool("password_available") == true)
    }

    /** 没有解析出网络时返回状态不可用。 */
    @Test
    fun `Wi-Fi 凭据无结果`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("nothing here"))
        val outcome = WifiCredentialsToolHandler(runner).execute(empty())
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, outcome.code())
    }

    // ---------------------------------------------------------------- 短信验证码

    /** 提取窗口内的 4 到 8 位验证码。 */
    @Test
    fun `短信验证码提取`() = runBlocking {
        val now = System.currentTimeMillis()
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                "Row: 0 address=10086, body=your code is 123456 valid 5 min, date=" + now,
            ),
        )
        val outcome = ReadSmsCodeToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertTrue(outcome.sensitive)
        assertEquals(1, outcome.intOrNull("count"))
        assertTrue(outcome.raw("codes").contains("123456"))
        assertFalse(outcome.raw("codes").contains("valid 5 min"))
    }

    /** 超出时间窗口的短信被忽略。 */
    @Test
    fun `短信超时被忽略`() = runBlocking {
        val old = System.currentTimeMillis() - 2 * 3_600_000L
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success("Row: 0 address=10086, body=code 654321, date=" + old),
        )
        val outcome = ReadSmsCodeToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertEquals(0, outcome.intOrNull("count"))
    }

    /** max_age_minutes 越界被裁剪到合法范围。 */
    @Test
    fun `短信回溯时长裁剪`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success(""))
        val outcome = ReadSmsCodeToolHandler(runner).execute(
            buildJsonObject { put("max_age_minutes", 99_999) },
        )
        assertNull(outcome.code())
        assertEquals(1_440, outcome.intOrNull("max_age_minutes"))
    }

    // ---------------------------------------------------------------- 位置

    /** 有位置时返回坐标。 */
    @Test
    fun `位置可用时返回坐标`() = runBlocking {
        facts.locationSample = AgentLocationSample.Available(
            latitude = 31.230416,
            longitude = 121.473701,
            accuracyMeters = 12f,
            ageMillis = 30_000L,
        )
        val outcome = GetCurrentLocationToolHandler(facts).execute(empty())
        assertNull(outcome.code())
        assertTrue(outcome.sensitive)
        assertEquals("available", outcome.text("status"))
        assertEquals(31.23042, outcome.text("latitude")!!.toDouble(), 0.00001)
    }

    /** 缺少定位权限时返回权限原因码。 */
    @Test
    fun `位置缺少权限`() = runBlocking {
        facts.locationSample = AgentLocationSample.Unavailable("permission_denied")
        val outcome = GetCurrentLocationToolHandler(facts).execute(empty())
        assertEquals(AgentToolErrorCodes.LOCATION_PERMISSION_REQUIRED, outcome.code())
    }

    /** 定位关闭时返回独立原因码。 */
    @Test
    fun `定位开关已关闭`() = runBlocking {
        facts.locationSample = AgentLocationSample.Unavailable("location_disabled")
        val outcome = GetCurrentLocationToolHandler(facts).execute(empty())
        assertEquals(AgentToolErrorCodes.LOCATION_DISABLED, outcome.code())
    }

    // ---------------------------------------------------------------- 设备环境

    /** 环境读取返回锁屏、铃声与环境字段。 */
    @Test
    fun `设备环境返回字段`() = runBlocking {
        facts.environmentLocked = true
        facts.environmentAudioOutput = "扬声器"
        facts.environmentExternalDisplay = false
        val outcome = GetDeviceEnvironmentToolHandler(facts).execute(empty())
        assertNull(outcome.code())
        assertTrue(outcome.sensitive)
        assertEquals("true", outcome.text("screen_locked"))
        assertEquals("normal", outcome.text("ringer_mode"))
        assertEquals("扬声器", outcome.text("audio_output"))
    }

    /** 环境项不可读时返回 null 而不是伪造值。 */
    @Test
    fun `设备环境不可读时为 null`() = runBlocking {
        facts.environmentLocked = null
        facts.environmentAudioOutput = null
        facts.environmentExternalDisplay = null
        val outcome = GetDeviceEnvironmentToolHandler(facts).execute(empty())
        assertNull(outcome.code())
        assertEquals("null", outcome.text("screen_locked"))
        assertEquals("null", outcome.text("audio_output"))
    }

    // ---------------------------------------------------------------- 应用使用统计

    /** 前台恢复与暂停配对后按时长倒序。 */
    @Test
    fun `使用统计按前台时长排序`() = runBlocking {
        val now = System.currentTimeMillis()
        val base = now - 60 * 60_000L
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                buildString {
                    appendLine(eventLine(base, "ACTIVITY_RESUMED", "com.a"))
                    appendLine(eventLine(base + 10 * 60_000L, "ACTIVITY_PAUSED", "com.a"))
                    appendLine(eventLine(base + 10 * 60_000L, "ACTIVITY_RESUMED", "com.b"))
                    appendLine(eventLine(base + 25 * 60_000L, "ACTIVITY_STOPPED", "com.b"))
                },
            ),
        )
        val outcome = AppUsageSummaryToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertTrue(outcome.sensitive)
        assertEquals(2, outcome.intOrNull("count"))
        assertEquals(true, outcome.bool("approximate"))
        assertTrue(outcome.raw("summary").indexOf("com.b") < outcome.raw("summary").indexOf("com.a"))
    }

    /** 没有可配对事件时返回状态不可用。 */
    @Test
    fun `使用统计无事件`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success("no events"))
        val outcome = AppUsageSummaryToolHandler(runner).execute(empty())
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, outcome.code())
    }

    /** 最近应用活动按包名过滤并返回最近时刻。 */
    @Test
    fun `最近应用活动返回最近时刻`() = runBlocking {
        val now = System.currentTimeMillis()
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                buildString {
                    appendLine(eventLine(now - 30 * 60_000L, "ACTIVITY_RESUMED", "com.a"))
                    appendLine(eventLine(now - 20 * 60_000L, "ACTIVITY_RESUMED", "com.b"))
                    appendLine(eventLine(now - 10 * 60_000L, "ACTIVITY_RESUMED", "com.a"))
                },
            ),
        )
        val outcome = RecentAppActivityToolHandler(runner).execute(
            buildJsonObject { put("package_name", "com.a") },
        )
        assertNull(outcome.code())
        assertEquals(1, outcome.intOrNull("count"))
        assertTrue(outcome.raw("activities").contains("com.a"))
    }

    /** 最近应用活动可读参数名与目录 Schema 一致。 */
    @Test
    fun `最近应用活动参数名与 Schema 一致`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.success(""))
        val outcome = RecentAppActivityToolHandler(runner).execute(
            buildJsonObject {
                put("package_name", "com.a")
                put("max_age_hours", 72)
                put("limit", 5)
            },
        )
        // 空输出时返回状态不可用，但参数已被 Schema 接受（不是 INVALID_ARGUMENTS）
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, outcome.code())
    }

    /** 拼装事件行。 */
    private fun eventLine(millis: Long, type: String, packageName: String): String {
        val time = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .format(
                java.time.Instant.ofEpochMilli(millis)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime(),
            )
        return "    time=\"$time\" type=$type package=$packageName flags=0x0 "
    }

    // ---------------------------------------------------------------- 健康摘要

    /** 健康数据源未接入时明确失败。 */
    @Test
    fun `健康摘要返回后端未接入`() = runBlocking {
        val outcome = GetHealthSummaryToolHandler().execute(
            buildJsonObject { put("days", 7) },
        )
        assertEquals(AgentToolErrorCodes.BACKEND_NOT_AVAILABLE, outcome.code())
        assertEquals(false, outcome.bool("available"))
    }

    /** days 越界被裁剪并在结果中体现。 */
    @Test
    fun `健康摘要天数裁剪`() = runBlocking {
        val outcome = GetHealthSummaryToolHandler().execute(
            buildJsonObject { put("days", 999) },
        )
        assertEquals(AgentToolErrorCodes.BACKEND_NOT_AVAILABLE, outcome.code())
        assertEquals(30, outcome.intOrNull("days"))
    }

    // ---------------------------------------------------------------- 通知

    /** 特权通道读取通知并解析标题正文。 */
    @Test
    fun `最近通知解析标题正文`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                """
                NotificationRecord(0x01: pkg=com.demo user=0 id=1 tag=null importance=3 key=0|com.demo|1|null|10001: Notification(channel=c))
                      when=1794979552290/1794979552290
                      extras={
                        android.title=String (构建完成)
                        android.text=String (用时 12 秒)
                      }
                """.trimIndent(),
            ),
        )
        val repository = PrivilegeAgentNotificationRepository(runner)
        val outcome = RecentNotificationsToolHandler(repository).execute(empty())
        assertNull(outcome.code())
        assertTrue(outcome.sensitive)
        assertEquals(1, outcome.intOrNull("count"))
        assertTrue(outcome.raw("notifications").contains("构建完成"))
        assertEquals("dumpsys_notification", outcome.text("source"))
    }

    /** 特权通道与通知使用权都不可用时返回授权引导。 */
    @Test
    fun `最近通知缺少访问权`() = runBlocking {
        runner.answerInOrder(FakeAgentPrivilegeCommandRunner.channelUnavailable())
        val repository = PrivilegeAgentNotificationRepository(runner)
        val outcome = RecentNotificationsToolHandler(repository).execute(empty())
        assertEquals(AgentToolErrorCodes.NOTIFICATION_ACCESS_REQUIRED, outcome.code())
    }

    /** 通知历史检索按关键词过滤并标注只检索快照。 */
    @Test
    fun `通知历史按关键词过滤`() = runBlocking {
        val repository = object : AgentNotificationRepository {
            override suspend fun currentNotifications(
                packageName: String?,
                limit: Int,
            ): AgentNotificationRead = AgentNotificationRead.Granted(
                notifications = listOf(
                    AgentNotificationEntry("com.a", "构建完成", "用时 12 秒", System.currentTimeMillis()),
                    AgentNotificationEntry("com.b", "外卖送达", "订单已送达", System.currentTimeMillis()),
                ),
                source = "fake",
            )
        }
        val outcome = SearchNotificationHistoryToolHandler(repository).execute(
            buildJsonObject { put("query", "构建") },
        )
        assertNull(outcome.code())
        assertEquals(1, outcome.intOrNull("count"))
        assertEquals(true, outcome.bool("history_limited"))
        assertTrue(outcome.raw("entries").contains("构建完成"))
    }

    /** 通知历史缺少访问权时返回授权引导。 */
    @Test
    fun `通知历史缺少访问权`() = runBlocking {
        val repository = object : AgentNotificationRepository {
            override suspend fun currentNotifications(
                packageName: String?,
                limit: Int,
            ): AgentNotificationRead = AgentNotificationRead.Denied
        }
        val outcome = SearchNotificationHistoryToolHandler(repository).execute(empty())
        assertEquals(AgentToolErrorCodes.NOTIFICATION_ACCESS_REQUIRED, outcome.code())
    }

    // ---------------------------------------------------------------- 技能 GitHub

    /** 检查仓库返回候选技能。 */
    @Test
    fun `检查 GitHub 返回候选`() = runBlocking {
        val discovery = SkillGitHubDiscovery(
            jsonTransport(
                """
                {"tree":[
                  {"path":"skills/alpha/SKILL.md"},
                  {"path":"skills/beta/SKILL.md"},
                  {"path":"README.md"}
                ]}
                """.trimIndent(),
            ),
        )
        val outcome = SkillsInspectGithubToolHandler(discovery).execute(
            buildJsonObject { put("repository", "openai/skills") },
        )
        assertNull(outcome.code())
        assertEquals(2, outcome.intOrNull("count"))
        assertTrue(outcome.raw("candidates").contains("alpha"))
        assertEquals("openai/skills", outcome.text("repository"))
    }

    /** 仓库地址非法时返回参数错误。 */
    @Test
    fun `检查 GitHub 地址非法`() = runBlocking {
        val discovery = SkillGitHubDiscovery(jsonTransport("{}"))
        val outcome = SkillsInspectGithubToolHandler(discovery).execute(
            buildJsonObject { put("repository", "not a repo") },
        )
        assertEquals(AgentToolErrorCodes.WEB_NETWORK_ERROR, outcome.code())
        assertTrue(outcome.raw("reason").contains("INVALID_REPOSITORY"))
    }

    /** 缺少 repository 参数时返回参数错误。 */
    @Test
    fun `检查 GitHub 缺少参数`() = runBlocking {
        val discovery = SkillGitHubDiscovery(jsonTransport("{}"))
        val outcome = SkillsInspectGithubToolHandler(discovery).execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, outcome.code())
    }

    /** 安装时发现阶段失败则不下载、不安装。 */
    @Test
    fun `从 GitHub 安装发现失败`() = runBlocking {
        val downloader = FakeDownloader()
        val installer = SkillPackageInstaller(
            root = Files.createTempDirectory("skill-install").toFile(),
            builtinSkillIds = { emptySet() },
        )
        val handler = SkillsInstallFromGithubToolHandler(
            discovery = SkillGitHubDiscovery(jsonTransport("{}")),
            downloader = downloader,
            installer = installer,
            workspace = FakeWorkspace(),
        )
        val outcome = handler.execute(
            buildJsonObject {
                put("repository", "not a repo")
                put("paths", kotlinx.serialization.json.buildJsonArray {
                    add(kotlinx.serialization.json.JsonPrimitive("skills/alpha"))
                })
            },
        )
        assertEquals(AgentToolErrorCodes.WEB_NETWORK_ERROR, outcome.code())
        assertEquals(false, downloader.called)
    }

    /** 缺少 paths 参数时返回参数错误。 */
    @Test
    fun `从 GitHub 安装缺少 paths`() = runBlocking {
        val handler = SkillsInstallFromGithubToolHandler(
            discovery = SkillGitHubDiscovery(jsonTransport("{}")),
            downloader = FakeDownloader(),
            installer = SkillPackageInstaller(
                root = Files.createTempDirectory("skill-install").toFile(),
                builtinSkillIds = { emptySet() },
            ),
            workspace = FakeWorkspace(),
        )
        val outcome = handler.execute(buildJsonObject { put("repository", "openai/skills") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, outcome.code())
    }

    // ---------------------------------------------------------------- 呈现到用户

    /** 没有小窗会话时返回虚拟屏不可用。 */
    @Test
    fun `呈现到用户无会话`() = runBlocking {
        handover.active = false
        val outcome = PresentToUserToolHandler(appController, handover).execute(empty())
        assertEquals(AgentToolErrorCodes.VIRTUAL_DISPLAY_UNAVAILABLE, outcome.code())
    }

    /** 会话存在时把目标应用移交到主屏并释放小窗。 */
    @Test
    fun `呈现到用户移交到主屏`() = runBlocking {
        handover.active = true
        handover.target = "com.demo"
        appController.launchResult = AgentAppLaunch.Started("com.demo", "示例", "main")
        val outcome = PresentToUserToolHandler(appController, handover).execute(
            buildJsonObject { put("reason", "已到支付页") },
        )
        assertNull(outcome.code())
        assertEquals("com.demo", outcome.text("package_name"))
        assertEquals("main", outcome.text("to_display"))
        assertEquals(true, outcome.bool("session_released"))
        assertTrue(handover.released)
    }

    /** 目标应用已卸载时返回应用不存在。 */
    @Test
    fun `呈现到用户应用不存在`() = runBlocking {
        handover.active = true
        handover.target = "com.demo"
        appController.launchResult = AgentAppLaunch.NotFound
        val outcome = PresentToUserToolHandler(appController, handover).execute(empty())
        assertEquals(AgentToolErrorCodes.APP_NOT_FOUND, outcome.code())
        assertFalse(handover.released)
    }

    /** 构造返回固定目录树与默认分支的 GitHub 通道。 */
    private fun jsonTransport(body: String): SkillGitHubTransport = object : SkillGitHubTransport {
        override fun get(url: String): Result<SkillHttpResponse> =
            Result.success(
                SkillHttpResponse(
                    code = 200,
                    body = if (url.contains("/git/trees/")) body else """{"default_branch":"main"}""",
                ),
            )
    }

    // ---------------------------------------------------------------- 实机数据回归

    /**
     * 真机 `/sys/class/net` 输出（Xiaomi 24117RK2CC）不含软热点接口时判定为关闭。
     *
     * 该输出同时包含 p2p0 与 wifi-aware0，用于确认它们不会被误判成热点接口。
     */
    @Test
    fun `实机接口列表不含热点接口`() = runBlocking {
        runner.answerInOrder(
            FakeAgentPrivilegeCommandRunner.success(
                listOf(
                    "dummy0",
                    "gre0",
                    "p2p0",
                    "r_rmnet_data0",
                    "rmnet_data0",
                    "wlan0",
                    "wifi-aware0",
                ).joinToString("\n"),
            ),
        )
        val outcome = GetHotspotToolHandler(runner).execute(empty())
        assertNull(outcome.code())
        assertFalse(outcome.bool("enabled") == true)
        assertEquals("null", outcome.text("interface"))
    }

    /**
     * 真机 `dumpsys notification --noredact` 片段可解析出包名、标题与正文。
     *
     * 片段取自 Xiaomi 24117RK2CC（Android 16）的输出，保留原始缩进与字段顺序。
     */
    @Test
    fun `实机通知转储片段可解析`() = runBlocking {
        val dump = listOf(
            "  Notification List:",
            "    NotificationRecord(0x075ab324: pkg=com.joker.defthand.debug user=UserHandle{0} id=536870911 " +
                "tag=null importance=2 key=0|com.joker.defthand.debug|536870911|null|10001: " +
                "Notification(channel=logcat shortcut=null))",
            "      uid=10231 userId=0",
            "      notification=",
            "            when=1794979552290/1794979552290",
            "            extras={",
            "                android.title=String (Logcat)",
            "                android.text=String (点击进入《 妙手 》日志调试界面)",
            "            }",
        ).joinToString("\n")
        val parsed = AgentNotificationDumpParser.parse(dump, null, 10)
        assertEquals(1, parsed.size)
        val entry = parsed.first()
        assertEquals("com.joker.defthand.debug", entry.packageName)
        assertEquals("Logcat", entry.title)
        assertEquals("点击进入《 妙手 》日志调试界面", entry.text)
        assertEquals(1794979552290L, entry.postTimeMillis)
    }

    /**
     * 真实通知转储按包名过滤时只保留目标应用。
     */
    @Test
    fun `实机通知转储按包名过滤`() = runBlocking {
        val dump = listOf(
            "    NotificationRecord(0x01: pkg=com.a user=UserHandle{0} id=1 tag=null importance=2 key=k1: Notification(channel=c))",
            "            extras={",
            "                android.title=String (A 标题)",
            "                android.text=String (A 正文)",
            "            }",
            "    NotificationRecord(0x02: pkg=com.b user=UserHandle{0} id=2 tag=null importance=2 key=k2: Notification(channel=c))",
            "            extras={",
            "                android.title=String (B 标题)",
            "                android.text=String (B 正文)",
            "            }",
        ).joinToString("\n")
        val parsed = AgentNotificationDumpParser.parse(dump, "com.b", 10)
        assertEquals(1, parsed.size)
        assertEquals("B 标题", parsed.first().title)
    }


    /**
     * 真机 `dumpsys wifi` 片段（Xiaomi 24117RK2CC）解析出 SSID，密钥被系统遮蔽时为 null。
     */
    @Test
    fun `实机 Wi-Fi 转储解析`() {
        val dump = listOf(
            "ID: 0 SSID: \"2705\" PROVIDER-NAME: null BSSID: null FQDN: null PRIO: 0 HIDDEN: false",
            "ID: 1 SSID: \"7Daysinn\" PROVIDER-NAME: null BSSID: null FQDN: null PRIO: 0 HIDDEN: false",
        ).joinToString("\n")
        val networks = AgentWifiConfigurationParser.parse(dump, null, 10)
        assertEquals(2, networks.size)
        assertEquals("2705", networks[0].ssid)
        assertNull(networks[0].password)
        assertEquals("7Daysinn", networks[1].ssid)
    }

    /**
     * 真机短信片段提取验证码；地址中的长串数字不会被当成验证码。
     */
    @Test
    fun `实机短信片段提取验证码`() {
        val now = System.currentTimeMillis()
        val dump = "Row: 0 address=12366, body=【云南税务】您的验证码是：373928（有效期为5分钟），请勿泄露给他人, date=" + now
        val codes = AgentSmsCodeParser.parse(dump, now - 60_000L)
        assertEquals(1, codes.size)
        assertEquals("373928", codes.first().code)
        assertEquals("12366", codes.first().address)
    }

    /**
     * 真机使用情况事件行可按前台时长聚合。
     */
    @Test
    fun `实机使用情况事件行聚合`() {
        val base = System.currentTimeMillis() - 3_600_000L
        val dump = listOf(
            "    time=\"" + stamp(base) + "\" type=ACTIVITY_RESUMED package=com.tencent.mm class=com.tencent.mm.ui.LauncherUI flags=0x0",
            "    time=\"" + stamp(base + 120_000L) + "\" type=ACTIVITY_PAUSED package=com.tencent.mm class=com.tencent.mm.ui.LauncherUI flags=0x0",
        ).joinToString("\n")
        val entries = AgentUsageEventParser.summarize(dump, base - 1_000L, 10)
        assertEquals(1, entries.size)
        assertEquals("com.tencent.mm", entries.first().packageName)
        assertEquals(120_000L, entries.first().foregroundMillis)
    }

    /** 格式化为真机事件时间文本。 */
    private fun stamp(millis: Long): String =
        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .format(
                java.time.Instant.ofEpochMilli(millis)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDateTime(),
            )
}

/** 测试用小窗会话假实现。 */
private class FakeDisplayHandover : AgentDisplayHandover {
    var active: Boolean = false
    var target: String? = null
    var released: Boolean = false

    override fun isSessionActive(): Boolean = active

    override suspend fun targetPackage(): String? = target

    override suspend fun releaseSession() {
        released = true
    }
}

/** 测试用下载通道假实现。 */
private class FakeDownloader : com.joker.defthand.feature.ai.impl.runtime.skill.SkillArchiveDownloader {
    var called: Boolean = false

    override fun download(owner: String, repository: String, ref: String, destination: File): Result<Unit> {
        called = true
        return Result.failure(IllegalStateException("测试不下载"))
    }
}

/** 测试用技能安装工作区。 */
private class FakeWorkspace : AgentSkillInstallWorkspace {
    override fun tempDirectory(): File = Files.createTempDirectory("skill-workspace").toFile()


}
