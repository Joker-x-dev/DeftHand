package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.impl.model.BuiltinTool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * 个人文档工具按固定作用域读写，不能选择其他会话或技能命名空间。
 * @param tool 个人文档工具类型
 * @param memory 主会话记忆仓库
 * @param allowed 核对长期记忆对应的读写开关
 */
internal class MindToolHandler(
    private val tool: BuiltinTool,
    private val memory: AgentMemoryRepository,
    private val allowed: (String) -> Boolean,
) : AgentToolHandler<JsonObject>(tool.id, JsonObject.serializer()) {

    /** 允许读取的主文档。 */
    private val volumes = mapOf(
        "focus" to AgentMemoryScope.Focus,
        "rapport" to AgentMemoryScope.Rapport,
        "memory" to AgentMemoryScope.Global,
    )

    /**
     * 解析参数并限制写入范围。
     * @param arguments 模型提交的请求
     * @return 结构化结果，不把私人正文写入会话历史
     */
    override suspend fun invoke(arguments: JsonObject): AgentToolOutcome = withContext(Dispatchers.IO) {
        try {
            require(memory.currentScope() == AgentMemoryScope.Global) { "仅主记忆仓库可访问个人文档" }
            val args = arguments.mapValues { (key, value) ->
                require(value is JsonPrimitive && value.contentOrNull != null) { "参数必须是非空标量" }
                require(if (key == "max_chars") !value.isString && value.content.toIntOrNull() != null else value.isString) {
                    "参数类型与工具定义不符"
                }
                value.content.trim()
            }
            // 共享长期记忆的入口遵守同一开关，禁止通过概览或遗忘绕过禁用设置。
            if (args["volume"] in setOf("all", "memory")) {
                require(allowed(BuiltinTool.MEMORY_GET.id)) { "请先在工具列表开启长期记忆读取" }
                if (tool != BuiltinTool.MIND_READ) {
                    require(allowed(BuiltinTool.MEMORY_WRITE.id)) { "请先在工具列表开启长期记忆写入" }
                }
            }
            when (tool) {
                BuiltinTool.MIND_READ -> read(args)
                BuiltinTool.MIND_UPDATE -> update(args)
                BuiltinTool.MIND_WRITE_BRIEF -> writeBrief(args)
                BuiltinTool.MIND_FORGET -> forget(args)
                else -> error("未知个人文档工具")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (invalid: IllegalArgumentException) {
            AgentToolOutcome.failure(AgentToolErrorCodes.INVALID_ARGUMENTS, invalid.message ?: "记忆参数无效")
        } catch (_: Exception) {
            AgentToolOutcome.failure(AgentToolErrorCodes.MEMORY_READ_FAILED, "个人文档访问失败，请重新读取。")
        }
    }

    /**
     * 按目标和字符预算读取，概览由三份文档平分预算。
     * @param args 读取参数
     * @return 正文、版本或笔记目录
     */
    private fun read(args: Map<String, String>): AgentToolOutcome {
        require(args.keys.all { it in setOf("volume", "query", "slug", "max_chars") }) { "未知读取参数" }
        val volume = args["volume"] ?: "focus"
        val query = args["query"].orEmpty()
        val limit = args["max_chars"]?.toIntOrNull()?.coerceIn(1000, 32000) ?: 12000
        require(query.length <= 300 && (volume == "briefs" || "slug" !in args)) { "检索参数无效" }
        return AgentToolOutcome.success(sensitive = true) {
            put("volume", volume)
            if (volume == "briefs" && "slug" !in args) {
                put("briefs", buildJsonArray {
                    memory.briefNames().filter { it.contains(query, true) }.forEach { add(JsonPrimitive(it)) }
                })
            } else {
                val targets = when (volume) {
                    "all" -> volumes
                    "briefs" -> mapOf("briefs" to AgentMemoryScope.Brief(args.getValue("slug")))
                    else -> mapOf(volume to requireNotNull(volumes[volume]) { "未知文档" })
                }
                for ((name, scope) in targets) {
                    val snapshot = memory.scoped(scope).snapshot()
                    val text = if (query.isBlank()) snapshot.content else snapshot.content.lineSequence()
                        .filter { it.contains(query, ignoreCase = true) }.joinToString("\n")
                    val budget = limit / targets.size
                    val data = buildJsonObject {
                        put("revision", snapshot.revision)
                        put("content", text.take(budget))
                        put("truncated", text.length > budget)
                    }
                    if (volume == "all") put(name, data) else data.forEach { (key, value) -> put(key, value) }
                }
            }
        }
    }

    /**
     * 精确修改一条记录。找不到指定旧内容时拒绝，不退化成追加。
     * @param args 文档、动作及版本
     * @return 写入结果
     */
    private fun update(args: Map<String, String>): AgentToolOutcome {
        require(args.keys.all { it in setOf("volume", "action", "section", "old_text", "content", "expected_revision") }) { "未知更新参数" }
        val scope = requireNotNull(volumes[args["volume"]]) { "请选择目标文档" }
        val repo = memory.scoped(scope)
        val before = repo.snapshot()
        require(args["expected_revision"] == before.revision) { "版本已变化，请重新读取目标文档" }
        val action = args["action"]
        val old = args["old_text"]
        require(action != "remove" || "content" !in args) { "删除只接受原文，不接受新内容" }
        val content = args["content"].orEmpty()
        val section = args["section"].orEmpty().ifBlank {
            if (old != null || action == "remove" || action == "replace") "" else when (scope) {
                AgentMemoryScope.Focus -> MindMarkdownStructuredCodec.FOCUS_SECTION_ACTIVE
                AgentMemoryScope.Rapport -> MindMarkdownStructuredCodec.RAPPORT_SECTION_CALIBRATION
                else -> MindMarkdownStructuredCodec.MEMORY_SECTION_CORE
            }
        }
        require(section.length <= 80 && section.none { it == '#' || it == '\n' || it == '\r' }) { "小节标题无效" }
        require(action in listOf("append", "upsert", "replace", "remove")) { "未知操作" }
        if (action != "remove") {
            require(content.isNotBlank() && content.length <= 3500 && !content.startsWith("#") &&
                '\n' !in content && '\r' !in content && !secret.containsMatchIn(content)) { "仅允许不含凭据的单行正文" }
        }
        val codec = MindMarkdownStructuredCodec
        val next = if (old != null || action == "remove" || action == "replace") {
            require(action != "append" && !old.isNullOrBlank() && !old.startsWith("#")) { "需要原文中的唯一条目" }
            val target = codec.parse(before.content).sections.filter {
                section.isBlank() || codec.canonicalizeSectionTitle(it.title) == codec.canonicalizeSectionTitle(section)
            }.flatMap { it.entries }.singleOrNull {
                it.text == old || it.rawLines.joinToString("\n").trim() == old
            }
            requireNotNull(target) { "原文未匹配或有多条匹配，未修改" }
            if (action == "remove") {
                codec.deleteItem(before.content, target.startLine, target.endLine, target.text)
            } else {
                codec.replaceItem(before.content, target.startLine, target.endLine, target.text, content, target.isBullet)
            }
        } else {
            codec.upsertSectionItem(before.content, section, content).content
        }
        return save(repo, before.revision, next)
    }

    /**
     * 新建或按版本覆盖一篇笔记。
     * @param args 笔记标识、标题和正文
     * @return 保存结果
     */
    private fun writeBrief(args: Map<String, String>): AgentToolOutcome {
        require(args.keys.all { it in setOf("slug", "title", "content", "expected_revision") }) { "未知笔记参数" }
        val scope = AgentMemoryScope.Brief(args["slug"].orEmpty())
        val title = args["title"].orEmpty()
        val body = args["content"].orEmpty()
        require(title.length in 1..100 && '\n' !in title && '\r' !in title && body.length in 1..12000 &&
            !secret.containsMatchIn("$title\n$body")) { "笔记为空、超长或包含敏感凭据" }
        val repo = memory.scoped(scope)
        val before = repo.snapshot()
        require(args["expected_revision"] == before.revision || (before.content.isEmpty() && "expected_revision" !in args)) {
            "请读取同名笔记并确认版本"
        }
        return save(repo, before.revision, "# $title\n\n$body")
    }

    /**
     * 删除单篇笔记或一条明确的记录，不支持跨文档批量删除。
     * @param args 删除目标与读取版本
     * @return 删除结果
     */
    private fun forget(args: Map<String, String>): AgentToolOutcome {
        val revision = requireNotNull(args["expected_revision"]) { "缺少目标版本" }
        val slug = args["brief_slug"]
        if (slug != null) {
            require(args.size == 2) { "一次只能删除一个目标" }
            val repo = memory.scoped(AgentMemoryScope.Brief(slug))
            require(repo.snapshot().content.isNotEmpty()) { "笔记不存在，未删除" }
            return save(repo, revision, "")
        }
        require(args.keys == setOf("query", "volume", "expected_revision")) { "需要文档和完整原文" }
        return update(mapOf("volume" to args.getValue("volume"), "action" to "remove",
            "old_text" to args.getValue("query"), "expected_revision" to revision))
    }

    /**
     * 统一处理并发更新及存储错误。
     * @param repo 文档仓库
     * @param revision 预期版本
     * @param text 新正文
     * @return 版本信息或错误
     */
    private fun save(repo: AgentMemoryRepository, revision: String, text: String): AgentToolOutcome =
        when (val result = repo.saveDocument(revision, text, forget = tool == BuiltinTool.MIND_FORGET)) {
            is AgentMemoryWriteResult.Success -> AgentToolOutcome.success(sensitive = true) {
                put("revision", result.snapshot.revision)
                put("byte_size", result.snapshot.byteSize)
            }
            is AgentMemoryWriteResult.Conflict -> AgentToolOutcome.failure("MEMORY_CONFLICT", "文档版本已变化，请重新读取")
            is AgentMemoryWriteResult.Failure -> AgentToolOutcome.failure(result.code, result.message)
        }

    private companion object {
        /** 拦截显式凭据和常见令牌格式。 */
        val secret = Regex("""(?i)(?:密码|验证码|密钥|password|api[_ -]?key|token)\s*[:=：是]\s*\S+|\bsk-[a-z0-9_-]{16,}|bearer\s+\S+""")
    }
}
