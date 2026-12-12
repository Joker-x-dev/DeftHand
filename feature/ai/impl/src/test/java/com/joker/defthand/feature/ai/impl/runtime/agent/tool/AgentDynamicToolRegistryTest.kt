package com.joker.defthand.feature.ai.impl.runtime.agent.tool

import com.joker.defthand.feature.ai.api.model.agent.AgentToolSchema
import com.joker.defthand.feature.ai.api.model.agent.LocalToolRequirement
import com.joker.defthand.feature.ai.api.model.agent.RootRequirement
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.execute

/**
 * 动态工具注册表测试。
 *
 * 覆盖运行期登记与注销、内置工具名冲突、同名覆盖以及并发登记安全。注册表同时驱动需求声明与
 * 目录发布，登记或清理不一致会让已断开的工具继续出现在模型目录，或让可执行工具失去权限声明。
 *
 * @author Joker.X
 */
class AgentDynamicToolRegistryTest {

    /** 待测需求注册表。 */
    private val requirements = DefaultAgentToolRequirementRegistry()

    /** 待测动态工具注册表。 */
    private val registry = AgentDynamicToolRegistry(requirements)

    /** 登记项默认执行器。 */
    private val executor = AgentDynamicToolExecutor { "执行结果" }

    /** 登记后同步写入需求声明并出现在快照中。 */
    @Test
    fun `登记写入需求声明与快照`() {
        val registration = registration("mcp_weather")
        assertTrue(registry.register(registration))

        assertEquals(registration.requirement, assertNotNull(requirements.find("mcp_weather")))
        assertEquals(listOf("mcp_weather"), registry.registrations().map { it.name })
        assertTrue(assertNotNull(registry.registrations().single()).attached)
    }

    /** 注销同时移除注册项与需求声明，重复注销返回空。 */
    @Test
    fun `注销清理注册项与需求声明`() {
        registry.register(registration("mcp_weather"))

        val removed = assertNotNull(registry.unregister("mcp_weather"))
        assertEquals("mcp_weather", removed.name)
        assertNull(requirements.find("mcp_weather"))
        assertTrue(registry.registrations().isEmpty())
        assertNull(registry.unregister("mcp_weather"))
    }

    /** 内置工具同名登记被拒绝，注册表保持内置声明。 */
    @Test
    fun `内置工具同名登记被拒绝`() {
        val builtIn = assertNotNull(requirements.find("tap"))

        assertFalse(registry.register(registration("tap", RootRequirement.REQUIRED)))

        assertEquals(builtIn, requirements.find("tap"))
        assertEquals(RootRequirement.NONE, requirements.rootRequirement("tap"))
        assertTrue(registry.registrations().isEmpty())
    }

    /** 内置工具的静态声明不可注销。 */
    @Test
    fun `内置工具不可注销`() {
        assertNull(registry.unregister("tap"))
        assertEquals(RootRequirement.NONE, requirements.rootRequirement("tap"))
    }

    /** 同名动态工具重复登记按最新声明覆盖。 */
    @Test
    fun `同名动态登记覆盖旧声明`() {
        registry.register(registration("mcp_weather", RootRequirement.PARTIAL))
        registry.register(registration("mcp_weather", RootRequirement.NONE))

        assertEquals(1, registry.registrations().size)
        assertEquals(RootRequirement.NONE, requirements.rootRequirement("mcp_weather"))
    }

    /** 空白工具名拒绝登记。 */
    @Test
    fun `空白工具名拒绝登记`() {
        assertFailsWith<IllegalArgumentException> { registry.register(registration("   ")) }
    }

    /** 并发登记与注销不会丢失已登记项或残留已注销项。 */
    @Test
    fun `并发登记与注销安全`() {
        val threads = 8
        val perThread = 120
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)

        repeat(threads) { threadIndex ->
            pool.execute {
                start.await()
                repeat(perThread) { itemIndex ->
                    val name = "mcp_tool_" + threadIndex + "_" + itemIndex
                    registry.register(registration(name))
                    // 并发读取不应阻塞登记，也不应读到未接入的注册项。
                    registry.registrations().forEach { registration ->
                        assertTrue(registration.attached, "未接入的注册项出现在快照：" + registration.name)
                    }
                    if (itemIndex % 2 == 0) registry.unregister(name)
                }
                done.countDown()
            }
        }

        start.countDown()
        assertTrue(done.await(CONCURRENT_TIMEOUT_SECONDS, TimeUnit.SECONDS), "并发登记未在超时内完成")
        pool.shutdown()

        val remaining = registry.registrations()
        assertEquals(threads * perThread / 2, remaining.size)
        remaining.forEach { registration ->
            assertNotNull(requirements.find(registration.name), "注册项缺少需求声明：" + registration.name)
        }
        assertEquals(
            remaining.size,
            remaining.map { it.name }.distinct().size,
            "并发登记后出现重复注册项",
        )
    }

    /** 构造外部工具登记项。 */
    private fun registration(
        name: String,
        rootRequirement: RootRequirement = RootRequirement.NONE,
        attached: Boolean = true,
    ): AgentDynamicToolRegistration = AgentDynamicToolRegistration(
        name = name,
        description = "外部工具说明",
        parameters = AgentToolSchema.parameters(
            properties = mapOf("query" to AgentToolSchema.text("检索词")),
            required = listOf("query"),
        ),
        requirement = LocalToolRequirement(rootRequirement),
        executor = if (attached) executor else null,
    )

    /** 测试常量。 */
    private companion object {

        /** 并发用例的完成超时时间。 */
        const val CONCURRENT_TIMEOUT_SECONDS = 30L
    }
}
