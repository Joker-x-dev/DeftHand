package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.assertEquals
import kotlin.test.assertIs
import org.junit.Test

/** 用独立内存存储验证个人文档读写边界。 */
class MindToolHandlerTest {
    /** 历史只保留同一主文档的十个版本，冲突不覆盖，遗忘不留历史副本。 */
    @Test
    fun boundedVersionHistory() {
        val focus = memory.scoped(AgentMemoryScope.Focus)
        val initial = focus.snapshot()
        repeat(13) { index ->
            assertIs<AgentMemoryWriteResult.Success>(focus.saveDocument(focus.snapshot().revision, "事项 $index"))
        }
        assertEquals((11 downTo 2).map { "事项 $it" }, focus.history())
        assertIs<AgentMemoryWriteResult.Conflict>(focus.saveDocument(initial.revision, "过时内容"))
        assertEquals("事项 11", focus.history().first())
        assertEquals(emptyList<String>(), memory.history())
        focus.saveDocument(focus.snapshot().revision, focus.history().first())
        assertEquals("事项 11", focus.snapshot().content)
        focus.saveDocument(focus.snapshot().revision, "保留内容", forget = true)
        assertEquals(emptyList<String>(), focus.history())
        focus.saveDocument(focus.snapshot().revision, "新内容")
        focus.saveDocument(focus.snapshot().revision, "")
        assertEquals(emptyList<String>(), focus.history())
    }

    /** 每个用例独享存储。 */
    private val store = FakeAgentMemoryStore()

    /** 复用生产仓库的版本校验。 */
    private val memory = AgentMemoryRepository(store)

    /**
     * 通过执行器的实际解码入口提交请求。
     * @param tool 目标工具
     * @param fields 请求参数
     * @return 结果中的成功标志
     */
    private suspend fun call(tool: BuiltinTool, vararg fields: Pair<String, String>): Boolean {
        val result = MindToolHandler(tool, memory) { true }.execute(buildJsonObject {
            fields.forEach { (key, value) -> put(key, value) }
        })
        return result.payload["ok"] == JsonPrimitive(true)
    }

    /** 概览不能绕过长期记忆读取开关，更新不能绕过写入开关。 */
    @Test
    fun respectsSharedMemorySwitches() = runBlocking {
        val read = MindToolHandler(BuiltinTool.MIND_READ, memory) { false }
        for (volume in listOf("memory", "all")) {
            val result = read.execute(buildJsonObject { put("volume", volume) })
            assertEquals(JsonPrimitive(false), result.payload["ok"])
        }
        val update = MindToolHandler(BuiltinTool.MIND_UPDATE, memory) { it == BuiltinTool.MEMORY_GET.id }
        val result = update.execute(buildJsonObject {
            put("volume", "memory")
            put("action", "append")
            put("expected_revision", memory.snapshot().revision)
            put("content", "禁止写入")
        })
        assertEquals(JsonPrimitive(false), result.payload["ok"])
        assertEquals("", memory.snapshot().content)
    }

    /** 个人文档互不覆盖，旧版本和不明确的删除均拒绝。 */
    @Test
    fun updatesAndForget() = runBlocking {
        val original = memory.snapshot()
        val focus = memory.scoped(AgentMemoryScope.Focus)
        val args = arrayOf("volume" to "focus", "action" to "append", "expected_revision" to original.revision)
        assertEquals(true, call(BuiltinTool.MIND_UPDATE, *args, "content" to "周五核对进度"))
        assertEquals(false, call(BuiltinTool.MIND_UPDATE, *args, "content" to "过期写入"))
        assertEquals(original, memory.snapshot())
        assertEquals("", memory.scoped(AgentMemoryScope.Rapport).snapshot().content)
        val read = MindToolHandler(BuiltinTool.MIND_READ, memory) { true }.execute(buildJsonObject { put("volume", "focus") })
        val doc = MindMarkdownStructuredCodec.parse(read.payload.getValue("content").jsonPrimitive.content)
        assertEquals("周五核对进度", doc.findSection("正在跟进")?.entries?.single()?.text)
        assertEquals(true, read.sensitive)
        val revision = "expected_revision" to focus.snapshot().revision
        assertEquals(false, call(BuiltinTool.MIND_FORGET, "volume" to "focus", revision, "query" to "周五"))
        assertEquals(true, call(BuiltinTool.MIND_FORGET, "volume" to "focus", revision, "query" to "周五核对进度"))
        assertEquals(emptyList<Any>(), MindMarkdownStructuredCodec.parse(focus.snapshot().content).sections.flatMap { it.entries })
    }

    /** 笔记路径、明文凭据和同名覆盖保护。 */
    @Test
    fun briefIsolation() = runBlocking {
        val title = "title" to "测试资料"
        val slug = "slug" to "test-note"
        val body = "content" to "仅供测试"
        assertEquals(false, call(BuiltinTool.MIND_WRITE_BRIEF, "slug" to "../global", title, body))
        assertEquals(false, call(BuiltinTool.MIND_WRITE_BRIEF, slug, title, "content" to "验证码：123456"))
        assertEquals(true, call(BuiltinTool.MIND_WRITE_BRIEF, slug, title, body))
        assertEquals(false, call(BuiltinTool.MIND_WRITE_BRIEF, slug, title, body))
        assertEquals(listOf("test-note"), memory.briefNames())
        val note = memory.scoped(AgentMemoryScope.Brief("test-note")).snapshot()
        assertEquals(true, call(BuiltinTool.MIND_FORGET, "brief_slug" to "test-note", "expected_revision" to note.revision))
        assertEquals(emptyList(), memory.briefNames())
    }

    /** 大文档一次提交，失败不留下半篇内容。 */
    @Test
    fun documentCommit() {
        val document = "示例".repeat(2500) + "\n\n末行\n"
        assertIs<AgentMemoryWriteResult.Success>(memory.saveDocument(memory.snapshot().revision, document))
        val saved = memory.snapshot()
        assertEquals(document, saved.content)
        store.failWrites = true
        assertIs<AgentMemoryWriteResult.Failure>(memory.saveDocument(saved.revision, "修改内容"))
        assertEquals(saved, memory.snapshot())
    }
}
