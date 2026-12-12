package com.joker.defthand.feature.ai.impl.runtime.subagent

import com.joker.defthand.feature.ai.api.datastore.SubagentProfileStoreDataSource
import com.joker.defthand.feature.ai.api.model.subagent.SubagentProfileEntries
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text
import com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor.execute

/**
 * 子代理档案管理工具测试。
 *
 * 核对列举、查看、保存与删除四个动作：内置档案只读、自定义档案可增删、未知动作给出稳定失败码，
 * 结果载荷固定包含 ok 标记。
 *
 * @author Joker.X
 */
class SubagentProfileToolHandlerTest {

    /** 内存数据源。 */
    private class FakeStore : SubagentProfileStoreDataSource {

        /** 已保存集合。 */
        var saved: SubagentProfileEntries? = null

        override suspend fun readEntries(): SubagentProfileEntries? = saved

        override suspend fun writeEntries(entries: SubagentProfileEntries): Result<Unit> {
            saved = entries
            return Result.success(Unit)
        }

        override suspend fun clearEntries(): Result<Unit> {
            saved = null
            return Result.success(Unit)
        }
    }

    /** 测试用 JSON 编解码。 */
    private val json = Json { encodeDefaults = true }

    /** 构造待测处理器。 */
    private fun handler(): SubagentProfileToolHandler {
        val repository = SubagentProfileRepositoryImpl(
            FakeStore(),
            CoroutineScope(Dispatchers.Unconfined),
        )
        return SubagentProfileToolHandler(repository, SubagentProfileCatalog(repository))
    }

    /** 执行一次档案管理工具调用。 */
    private suspend fun SubagentProfileToolHandler.call(
        action: String,
        name: String = "",
        summary: String = "",
        role: String = "",
    ): JsonObject {
        val arguments = SubagentProfileArguments(
            action = action,
            name = name,
            summary = summary,
            roleInstruction = role,
        )
        val encoded = json.encodeToJsonElement(SubagentProfileArguments.serializer(), arguments)
        return execute(encoded.jsonObject).let { outcome -> outcome.payload }
    }

    /** 读取载荷中的文本字段。 */
    private fun JsonObject.text(key: String): String =
        getValue(key).jsonPrimitive.content

    /** 列举动作返回内置档案。 */
    @Test
    fun `列举返回内置档案`() = runBlocking {
        val payload = handler().call("list")
        assertEquals("true", payload.text("ok"))
        val names = payload.getValue("profiles").jsonArray
            .map { element -> element.jsonObject.getValue("name").jsonPrimitive.content }
        assertTrue(names.containsAll(SubagentBuiltinProfiles.NAMES))
    }

    /** 保存自定义档案后可再次查看。 */
    @Test
    fun `保存并查看自定义档案`() = runBlocking {
        val handler = handler()
        val saved = handler.call(
            action = "save",
            name = "log-auditor",
            summary = "日志审计",
            role = "定位异常堆栈",
        )
        assertEquals("true", saved.text("ok"))
        val found = handler.call("get", name = "log-auditor")
        assertEquals("log-auditor", found.text("name"))
        assertEquals("定位异常堆栈", found.text("roleInstruction"))
    }

    /** 内置档案不可保存与删除。 */
    @Test
    fun `内置档案只读`() = runBlocking {
        val handler = handler()
        val saved = handler.call(
            action = "save",
            name = "explore",
            summary = "覆盖",
            role = "覆盖",
        )
        assertEquals(SubagentErrorCodes.BUILTIN_IMMUTABLE, saved.text("code"))
        val deleted = handler.call("delete", name = "explore")
        assertEquals(SubagentErrorCodes.BUILTIN_IMMUTABLE, deleted.text("code"))
    }

    /** 未知档案名与未知动作给出稳定原因码。 */
    @Test
    fun `未知档案与动作给出原因码`() = runBlocking {
        val handler = handler()
        assertEquals(
            SubagentErrorCodes.PROFILE_MISSING,
            handler.call("get", name = "missing").text("code"),
        )
        assertEquals(
            SubagentErrorCodes.UNKNOWN_ACTION,
            handler.call("unknown").text("code"),
        )
    }

    /** 删除自定义档案后不再存在。 */
    @Test
    fun `删除自定义档案`() = runBlocking {
        val handler = handler()
        handler.call(action = "save", name = "log-auditor", summary = "日志审计", role = "定位异常")
        val deleted = handler.call("delete", name = "log-auditor")
        assertEquals("true", deleted.text("ok"))
        val found = handler.call("get", name = "log-auditor")
        assertEquals(SubagentErrorCodes.PROFILE_MISSING, found.text("code"))
    }

    /** 参数类型不符时返回参数失败载荷。 */
    @Test
    fun `参数类型不符返回失败`() = runBlocking {
        val handler = handler()
        val outcome = handler.execute(
            JsonObject(
                mapOf(
                    "action" to JsonPrimitive("list"),
                    "unknownField" to JsonPrimitive(true),
                ),
            ),
        )
        assertEquals("false", outcome.payload.text("ok"))
        assertEquals("INVALID_ARGUMENTS", outcome.payload.text("code"))
    }
}
