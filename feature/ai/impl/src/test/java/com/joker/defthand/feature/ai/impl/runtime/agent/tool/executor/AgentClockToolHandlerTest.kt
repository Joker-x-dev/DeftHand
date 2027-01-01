package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.paused

/**
 * 时间提醒工具执行器测试。
 *
 * 覆盖闹钟与计时器的参数校验、重复星期去重、系统时钟应用缺失与页面退回，以及闹钟与计时器
 * 读取的筛选、分页、权限拒绝和数据不可用。
 *
 * @author Joker.X
 */
class AgentClockToolHandlerTest {

    /** 时钟控制器假实现。 */
    private val clock = FakeAgentClockController()

    /** 创建闹钟执行器。 */
    private val setAlarmHandler = SetAlarmToolHandler(clock)

    /** 创建计时器执行器。 */
    private val setTimerHandler = SetTimerToolHandler(clock)

    /** 读取闹钟执行器。 */
    private val listAlarmsHandler = ListAlarmsToolHandler(clock)

    /** 读取计时器执行器。 */
    private val listTimersHandler = ListActiveTimersToolHandler(clock)

    /** 闹钟参数完整传递并返回结果。 */
    @Test
    fun `创建闹钟传递全部参数`() = runBlocking {
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 7)
                put("minute", 30)
                put("label", " 起床 ")
                put(
                    "repeat_days",
                    buildJsonArray {
                        add(JsonPrimitive("mon"))
                        add(JsonPrimitive("fri"))
                    },
                )
                put("vibrate", false)
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(JsonPrimitive(true), result.payload["submitted"])
        assertEquals(JsonPrimitive(false), result.payload["verified"])
        val spec = clock.alarmSpecs.single()
        assertEquals(7, spec.hour)
        assertEquals(30, spec.minute)
        assertEquals("起床", spec.label)
        assertEquals(listOf(AgentAlarmDay.MONDAY, AgentAlarmDay.FRIDAY), spec.repeatDays)
        assertEquals(false, spec.vibrate)
        assertEquals("[\"mon\",\"fri\"]", result.payload["repeat_days"].toString())
    }

    /** 重复星期包含重复取值被拒绝。 */
    @Test
    fun `重复星期被拒绝`() = runBlocking {
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 7)
                put("minute", 0)
                put(
                    "repeat_days",
                    buildJsonArray {
                        add(JsonPrimitive("mon"))
                        add(JsonPrimitive("mon"))
                    },
                )
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(clock.alarmSpecs.isEmpty())
    }

    /** 闹钟小时越界被拒绝。 */
    @Test
    fun `闹钟小时越界`() = runBlocking {
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 24)
                put("minute", 0)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(clock.alarmSpecs.isEmpty())
    }

    /** 闹钟分钟越界被拒绝。 */
    @Test
    fun `闹钟分钟越界`() = runBlocking {
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 8)
                put("minute", 60)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 闹钟标签超长被拒绝。 */
    @Test
    fun `闹钟标签超长`() = runBlocking {
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 8)
                put("minute", 0)
                put("label", "a".repeat(101))
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 时钟应用缺失返回独立原因码。 */
    @Test
    fun `时钟应用缺失`() = runBlocking {
        clock.alarmWriteResult = AgentClockWrite.Unavailable
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 8)
                put("minute", 0)
            },
        )
        assertEquals(AgentToolErrorCodes.CLOCK_APP_UNAVAILABLE, result.codeOrNull())
    }

    /** 需要打开时钟页面时返回独立原因码。 */
    @Test
    fun `闹钟退回时钟页面`() = runBlocking {
        clock.alarmWriteResult = AgentClockWrite.UiFallback
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 8)
                put("minute", 0)
            },
        )
        assertEquals(AgentToolErrorCodes.CLOCK_UI_FALLBACK, result.codeOrNull())
    }

    /** 系统拒绝闹钟写入返回独立原因码。 */
    @Test
    fun `闹钟写入被拒绝`() = runBlocking {
        clock.alarmWriteResult = AgentClockWrite.Rejected
        val result = setAlarmHandler.execute(
            buildJsonObject {
                put("hour", 8)
                put("minute", 0)
            },
        )
        assertEquals(AgentToolErrorCodes.CLOCK_ACTION_REJECTED, result.codeOrNull())
    }

    /** 计时器参数完整传递。 */
    @Test
    fun `创建计时器传递参数`() = runBlocking {
        val result = setTimerHandler.execute(
            buildJsonObject {
                put("duration_seconds", 90)
                put("label", "泡面")
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals(JsonPrimitive(true), result.payload["submitted"])
        assertEquals(JsonPrimitive(false), result.payload["verified"])
        assertEquals(AgentTimerSpec(90, "泡面"), clock.timerSpecs.single())
        assertEquals("90", result.payload["duration_seconds"].toString())
    }

    /** 计时器时长为零被拒绝。 */
    @Test
    fun `计时器时长越界`() = runBlocking {
        val result = setTimerHandler.execute(buildJsonObject { put("duration_seconds", 0) })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
        assertTrue(clock.timerSpecs.isEmpty())
    }

    /** 计时器时长超过一天被拒绝。 */
    @Test
    fun `计时器超过一天`() = runBlocking {
        val result = setTimerHandler.execute(buildJsonObject { put("duration_seconds", 86_401) })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 读取闹钟按条件筛选并分页。 */
    @Test
    fun `读取闹钟筛选分页`() = runBlocking {
        clock.alarmReadResult = AgentAlarmRead.Data(
            listOf(
                AgentAlarmEntry(1, 7, 0, listOf(AgentAlarmDay.MONDAY), true, "上班", true),
                AgentAlarmEntry(2, 7, 30, emptyList(), false, "起床", true),
                AgentAlarmEntry(3, 7, 0, emptyList(), true, "上班打卡", false),
            ),
        )
        val result = listAlarmsHandler.execute(
            buildJsonObject {
                put("enabled_only", true)
                put("query", "上班")
                put("hour", 7)
                put("limit", 1)
                put("offset", 0)
            },
        )
        assertEquals(null, result.codeOrNull())
        assertEquals("1", result.payload["count"].toString())
        assertEquals("2", result.payload["total"].toString())
        assertEquals("true", result.payload["has_more"].toString())
        assertEquals("1", result.payload["next_offset"].toString())
        assertTrue(result.payload["alarms"].toString().contains("上班"))
    }

    /** 关闭启用筛选后可读到停用闹钟。 */
    @Test
    fun `读取全部闹钟`() = runBlocking {
        clock.alarmReadResult = AgentAlarmRead.Data(
            listOf(AgentAlarmEntry(1, 23, 59, emptyList(), false, "", true)),
        )
        val result = listAlarmsHandler.execute(buildJsonObject { put("enabled_only", false) })
        assertEquals(null, result.codeOrNull())
        assertEquals("1", result.payload["count"].toString())
        assertEquals("false", result.payload["has_more"].toString())
    }

    /** 读取闹钟被系统拒绝。 */
    @Test
    fun `读取闹钟权限拒绝`() = runBlocking {
        clock.alarmReadResult = AgentAlarmRead.PermissionDenied
        val result = listAlarmsHandler.execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.CLOCK_DATA_PERMISSION_DENIED, result.codeOrNull())
    }

    /** 闹钟数据不可读返回独立原因码。 */
    @Test
    fun `读取闹钟数据不可用`() = runBlocking {
        clock.alarmReadResult = AgentAlarmRead.Unavailable
        val result = listAlarmsHandler.execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.CLOCK_DATA_UNAVAILABLE, result.codeOrNull())
    }

    /** 闹钟分页参数越界被拒绝。 */
    @Test
    fun `闹钟分页参数越界`() = runBlocking {
        val result = listAlarmsHandler.execute(
            buildJsonObject {
                put("offset", -1)
                put("limit", 51)
            },
        )
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }

    /** 读取计时器返回剩余时间与暂停状态。 */
    @Test
    fun `读取活动计时器`() = runBlocking {
        clock.timerReadResult = AgentTimerRead.Data(
            listOf(
                AgentTimerEntry(1, 30, false, "泡面"),
                AgentTimerEntry(2, 120, true, "茶"),
            ),
        )
        val result = listTimersHandler.execute(buildJsonObject { put("limit", 1) })
        assertEquals(null, result.codeOrNull())
        assertEquals("1", result.payload["count"].toString())
        assertEquals("2", result.payload["total"].toString())
        assertTrue(result.payload["timers"].toString().contains("\"paused\":false"))
    }

    /** 读取计时器被系统拒绝。 */
    @Test
    fun `读取计时器权限拒绝`() = runBlocking {
        clock.timerReadResult = AgentTimerRead.PermissionDenied
        val result = listTimersHandler.execute(buildJsonObject { })
        assertEquals(AgentToolErrorCodes.CLOCK_DATA_PERMISSION_DENIED, result.codeOrNull())
    }

    /** 计时器数量越界被拒绝。 */
    @Test
    fun `计时器数量越界`() = runBlocking {
        val result = listTimersHandler.execute(buildJsonObject { put("limit", 0) })
        assertEquals(AgentToolErrorCodes.INVALID_ARGUMENTS, result.codeOrNull())
    }
}
