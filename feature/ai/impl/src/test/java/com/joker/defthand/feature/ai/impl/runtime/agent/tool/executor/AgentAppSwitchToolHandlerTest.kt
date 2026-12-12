package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/**
 * 应用切换工具执行器测试。
 *
 * 覆盖应用检索的参数与结果组织、按包名与应用名启动、自身目标拦截，以及未安装、无启动入口、
 * 虚拟屏缺失与系统拒绝的区分，URI 打开覆盖 scheme 与可处理性判定。
 *
 * @author Joker.X
 */
class AgentAppSwitchToolHandlerTest {

    /** 应用控制器假实现。 */
    private val controller = FakeAgentAppController()

    /** 应用检索执行器。 */
    private val searchHandler = SearchAppsToolHandler(controller)

    /** 应用启动执行器。 */
    private val launchHandler = LaunchAppToolHandler(controller)

    /** URI 打开执行器。 */
    private val uriHandler = OpenUriToolHandler(controller)

    /** 检索结果按包名、显示名与系统应用组织。 */
    @Test
    fun `检索结果按应用组织`() = runBlocking {
        controller.searchResult = AgentAppSearch.Results(
            entries = listOf(
                AgentAppEntry("com.example.alpha", "Alpha", false),
                AgentAppEntry("com.example.beta", "Beta", true),
            ),
            matched = 3,
        )
        val result = searchHandler.execute(
            buildJsonObject {
                put("query", "alpha")
                put("include_system", true)
                put("limit", 5)
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf(Triple("alpha", true, 5)), controller.searches)
        assertEquals("2", result.payload["count"].toString())
        assertEquals("3", result.payload["total_matches"].toString())
        assertEquals("true", result.payload["truncated"].toString())
        assertTrue(result.payload["apps"].toString().contains("com.example.alpha"))
        assertTrue(result.payload["apps"].toString().contains("\"system_app\":true"))
    }

    /** 空关键词被拒绝。 */
    @Test
    fun `空关键词被拒绝`() = runBlocking {
        val result = searchHandler.execute(buildJsonObject { put("query", "  ") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(controller.searches.isEmpty())
    }

    /** 检索数量越界被拒绝。 */
    @Test
    fun `检索数量越界被拒绝`() = runBlocking {
        val result = searchHandler.execute(
            buildJsonObject {
                put("query", "微信")
                put("limit", 21)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 应用枚举失败返回状态不可用。 */
    @Test
    fun `应用枚举失败`() = runBlocking {
        controller.searchResult = AgentAppSearch.Unavailable
        val result = searchHandler.execute(buildJsonObject { put("query", "微信") })
        assertEquals(AgentToolErrorCodes.STATE_UNAVAILABLE, result.codeOrNull())
    }

    /** 按包名启动并返回启动状态。 */
    @Test
    fun `按包名启动`() = runBlocking {
        val result = launchHandler.execute(
            buildJsonObject {
                put("package_name", "com.example.alpha")
                put("display", "main")
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("com.example.alpha" to AgentLaunchDisplay.MAIN), controller.launches)
        assertEquals("main", result.payload["display"].toString().trim('"'))
        assertEquals("requested", result.payload["launch_status"].toString().trim('"'))
    }

    /** 按应用名解析包名后启动。 */
    @Test
    fun `按应用名启动`() = runBlocking {
        controller.labels = mapOf("微信" to "com.tencent.mm")
        controller.launchResult = AgentAppLaunch.Started("com.tencent.mm", "微信", "virtual")
        val result = launchHandler.execute(
            buildJsonObject {
                put("app_name", "微信")
                put("display", "auto")
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("com.tencent.mm" to AgentLaunchDisplay.AUTO), controller.launches)
        assertEquals("virtual", result.payload["display"].toString().trim('"'))
    }

    /** 包名未安装且同时给出应用名时按应用名回落。 */
    @Test
    fun `包名未安装按应用名回落`() = runBlocking {
        controller.installed = emptySet()
        controller.labels = mapOf("微信" to "com.tencent.mm")
        controller.launchResult = AgentAppLaunch.Started("com.tencent.mm", "微信", "main")
        val result = launchHandler.execute(
            buildJsonObject {
                put("package_name", "com.example.stale")
                put("app_name", "微信")
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("com.tencent.mm" to AgentLaunchDisplay.AUTO), controller.launches)
    }

    /** 应用名无法解析返回应用不存在。 */
    @Test
    fun `应用名无法解析`() = runBlocking {
        val result = launchHandler.execute(buildJsonObject { put("app_name", "不存在") })
        assertEquals(AgentToolErrorCodes.APP_NOT_FOUND, result.codeOrNull())
        assertTrue(controller.launches.isEmpty())
    }

    /** 目标为本应用自身时不启动。 */
    @Test
    fun `目标为自身时不启动`() = runBlocking {
        val result = launchHandler.execute(
            buildJsonObject { put("package_name", controller.selfPackageName) },
        )
        assertEquals(AgentToolErrorCodes.APP_SELF_TARGET, result.codeOrNull())
        assertTrue(controller.launches.isEmpty())
    }

    /** 未安装目标返回应用不存在。 */
    @Test
    fun `未安装目标`() = runBlocking {
        controller.launchResult = AgentAppLaunch.NotFound
        val result = launchHandler.execute(buildJsonObject { put("package_name", "com.example.gone") })
        assertEquals(AgentToolErrorCodes.APP_NOT_FOUND, result.codeOrNull())
    }

    /** 没有启动入口返回独立原因码。 */
    @Test
    fun `没有启动入口`() = runBlocking {
        controller.launchResult = AgentAppLaunch.NoLaunchEntry
        val result = launchHandler.execute(buildJsonObject { put("package_name", "com.example.service") })
        assertEquals(AgentToolErrorCodes.APP_LAUNCH_UNAVAILABLE, result.codeOrNull())
    }

    /** 缺少虚拟屏会话返回独立原因码。 */
    @Test
    fun `虚拟屏会话缺失`() = runBlocking {
        controller.launchResult = AgentAppLaunch.VirtualUnavailable
        val result = launchHandler.execute(
            buildJsonObject {
                put("package_name", "com.example.alpha")
                put("display", "virtual")
            },
        )
        assertEquals(AgentToolErrorCodes.VIRTUAL_DISPLAY_UNAVAILABLE, result.codeOrNull())
    }

    /** 系统拒绝启动返回独立原因码。 */
    @Test
    fun `系统拒绝启动`() = runBlocking {
        controller.launchResult = AgentAppLaunch.Rejected
        val result = launchHandler.execute(buildJsonObject { put("package_name", "com.example.alpha") })
        assertEquals(AgentToolErrorCodes.APP_LAUNCH_REJECTED, result.codeOrNull())
    }

    /** 缺少包名与应用名被拒绝。 */
    @Test
    fun `缺少启动目标`() = runBlocking {
        val result = launchHandler.execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 非法包名被拒绝。 */
    @Test
    fun `非法包名被拒绝`() = runBlocking {
        val result = launchHandler.execute(buildJsonObject { put("package_name", "com/example") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 合法 URI 交给系统处理。 */
    @Test
    fun `打开合法 URI`() = runBlocking {
        val result = uriHandler.execute(buildJsonObject { put("uri", "https://example.com/a") })
        assertEquals(null, result.codeOrNull())
        assertEquals(listOf("https://example.com/a"), controller.uris)
        assertEquals("https", result.payload["scheme"].toString().trim('"'))
    }

    /** 空 URI 被拒绝。 */
    @Test
    fun `空 URI 被拒绝`() = runBlocking {
        val result = uriHandler.execute(buildJsonObject { put("uri", "  ") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(controller.uris.isEmpty())
    }

    /** URI 包含控制字符被拒绝。 */
    @Test
    fun `URI 控制字符被拒绝`() = runBlocking {
        val result = uriHandler.execute(buildJsonObject { put("uri", "https://example.com/a\nb") })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 没有应用处理 URI 返回独立原因码。 */
    @Test
    fun `URI 无处理应用`() = runBlocking {
        controller.uriResult = AgentUriOpen.Unhandled
        val result = uriHandler.execute(buildJsonObject { put("uri", "demo://unknown") })
        assertEquals(AgentToolErrorCodes.URI_UNHANDLED, result.codeOrNull())
    }

    /** 被禁止的 scheme 返回独立原因码。 */
    @Test
    fun `URI scheme 不支持`() = runBlocking {
        controller.uriResult = AgentUriOpen.SchemeUnsupported
        val result = uriHandler.execute(buildJsonObject { put("uri", "file:///data/local/tmp/a") })
        assertEquals(AgentToolErrorCodes.URI_SCHEME_UNSUPPORTED, result.codeOrNull())
    }

    /** 系统拒绝打开 URI 返回独立原因码。 */
    @Test
    fun `URI 打开被拒绝`() = runBlocking {
        controller.uriResult = AgentUriOpen.Rejected
        val result = uriHandler.execute(buildJsonObject { put("uri", "tel:10086") })
        assertEquals(AgentToolErrorCodes.URI_OPEN_REJECTED, result.codeOrNull())
    }
}
