package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import org.junit.Test

/**
 * 工具参数解码测试。
 *
 * 逐个覆盖 Schema 解码的失败路径：缺少必填参数、枚举取值非法、字段类型不符与 Schema 未声明字段，
 * 全部返回 INVALID_ARGUMENTS，避免错误参数进入动作派发。
 *
 * @author Joker.X
 */
class AgentToolArgumentsTest {

    /** 动作执行接口假实现。 */
    private val gateway = FakeAgentToolActionGateway()

    /** 待测点击执行器。 */
    private val handler = TapToolHandler(
        coordinates = AgentCoordinateResolver(gateway, AgentToolObservationStore()),
        gateway = gateway,
    )

    /** 缺少必填参数时返回参数错误。 */
    @Test
    fun `缺少必填参数时返回参数错误`() = runBlocking {
        val result = handler.execute(
            buildJsonObject {
                put("x", 100)
                put("y", 200)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertEquals(0, gateway.taps.size)
    }

    /** 枚举取值非法时返回参数错误。 */
    @Test
    fun `枚举取值非法时返回参数错误`() = runBlocking {
        val result = handler.execute(
            buildJsonObject {
                put("x", 100)
                put("y", 200)
                put("coordinate_space", "pixel")
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 字段类型不符时返回参数错误。 */
    @Test
    fun `字段类型不符时返回参数错误`() = runBlocking {
        val result = handler.execute(
            buildJsonObject {
                put("x", "左边")
                put("y", 200)
                put("coordinate_space", "screen")
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** Schema 未声明的字段被拒绝。 */
    @Test
    fun `未声明字段被拒绝`() = runBlocking {
        val result = handler.execute(
            buildJsonObject {
                put("x", 100)
                put("y", 200)
                put("coordinate_space", "screen")
                put("duration_ms", 500)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 合法参数完成坐标换算并派发点击。 */
    @Test
    fun `合法参数派发点击`() = runBlocking {
        val result = handler.execute(
            buildJsonObject {
                put("x", 500)
                put("y", 500)
                put("coordinate_space", "normalized")
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(AgentToolPoint(540f, 1201f), gateway.taps.single())
    }
}
