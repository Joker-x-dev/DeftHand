package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import java.security.MessageDigest
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 记忆快照。
 *
 * [content] 是当前作用域的完整记忆文本，[revision] 是其 SHA-256 十六进制摘要，
 * 作为写入前置条件：模型必须使用最近一次读取或写入返回的版本，避免覆盖并发修改。
 *
 * @param content 记忆文本
 * @param revision 版本摘要
 * @param byteSize 文本的 UTF-8 字节数
 * @param lineCount 文本行数
 * @author Joker.X
 */
internal data class AgentMemorySnapshot(
    val content: String,
    val revision: String,
    val byteSize: Int,
    val lineCount: Int,
)

/**
 * 记忆读取分页。
 *
 * [content] 是渲染后的带行号文本：按行分页时为连续片段，检索时为命中行及其上下文。
 * [startLine] 与 [endLine] 是本次返回的闭区间行号，无内容时为 null；[hasMore] 表示还有未返回内容。
 *
 * @param snapshot 读取时的完整快照
 * @param content 渲染文本
 * @param startLine 首行行号
 * @param endLine 末行行号
 * @param hasMore 是否还有未返回内容
 * @param matchedLines 检索命中行数，分页读取时为返回行数
 * @author Joker.X
 */
internal data class AgentMemoryPage(
    val snapshot: AgentMemorySnapshot,
    val content: String,
    val startLine: Int?,
    val endLine: Int?,
    val hasMore: Boolean,
    val matchedLines: Int,
)

/**
 * 记忆读取结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentMemoryReadResult {

    /**
     * 读取成功。
     *
     * @param page 分页结果
     * @author Joker.X
     */
    data class Success(val page: AgentMemoryPage) : AgentMemoryReadResult

    /**
     * 读取失败。
     *
     * @param code 失败原因码
     * @param message 失败说明
     * @author Joker.X
     */
    data class Failure(val code: String, val message: String) : AgentMemoryReadResult
}

/**
 * 记忆写入结果。
 *
 * @author Joker.X
 */
internal sealed interface AgentMemoryWriteResult {

    /**
     * 写入成功。
     *
     * @param snapshot 写入后的快照
     * @author Joker.X
     */
    data class Success(val snapshot: AgentMemorySnapshot) : AgentMemoryWriteResult

    /**
     * 版本冲突，本次未写入。
     *
     * @param snapshot 当前快照
     * @author Joker.X
     */
    data class Conflict(val snapshot: AgentMemorySnapshot) : AgentMemoryWriteResult

    /**
     * 写入被规则拒绝。
     *
     * @param code 失败原因码
     * @param message 失败说明
     * @author Joker.X
     */
    data class Failure(val code: String, val message: String) : AgentMemoryWriteResult
}

/**
 * 记忆写入意图。
 *
 * 三种写入都携带版本前置条件：[ReplaceRange] 替换闭区间行（空内容表示删除），[Append] 追加独立段落，
 * [Clear] 清空当前作用域。行号与内容由工具参数给出，规则校验在仓库层完成。
 *
 * @author Joker.X
 */
internal sealed interface AgentMemoryMutation {

    /** 版本前置条件。 */
    val revision: String

    /**
     * 替换闭区间行。
     *
     * @param revision 版本前置条件
     * @param startLine 闭区间首行
     * @param endLine 闭区间末行
     * @param section 限制可修改的区段
     * @param content 替换内容，空内容表示删除
     * @author Joker.X
     */
    data class ReplaceRange(
        override val revision: String,
        val startLine: Int,
        val endLine: Int,
        val content: String,
        val section: MemorySection? = null,
    ) : AgentMemoryMutation

    /**
     * 追加独立段落。
     *
     * @param revision 版本前置条件
     * @param section 追加目标分区
     * @param content 追加内容
     * @author Joker.X
     */
    data class Append(
        override val revision: String,
        val content: String,
        val section: MemorySection? = null,
    ) : AgentMemoryMutation

    /**
     * 清空当前作用域。
     *
     * @param revision 版本前置条件
     * @author Joker.X
     */
    data class Clear(
        override val revision: String,
    ) : AgentMemoryMutation
}

/**
 * 记忆仓库。
 *
 * 在 [AgentMemoryStore] 之上实施记忆语义：作用域到存储键的映射、SHA-256 版本、纯文本行操作、
 * 按作用域隔离与容量上限。读取支持按行分页与不区分大小写检索，写入必须是原子局部更新，
 * 版本不一致时不写入并回传当前快照。
 *
 * 容量约束防止记忆无限膨胀：单作用域内容不超过 64 KiB 与 2000 行，单次写入不超过 3500 字符，
 * 已写入的作用域数量不超过 16 个。读取与写入串行执行，同一时刻只有一个操作能改变版本。
 *
 * @param store 记忆存储后端
 * @param scopeSource 当前作用域来源
 * @author Joker.X
 */
internal class AgentMemoryRepository(
    private val store: AgentMemoryStore,
    private val scopeSource: AgentMemoryScopeSource = GlobalAgentMemoryScopeSource(),
) {

    /** 读写互斥锁，保证版本校验与写入原子。 */
    private val lock: Any = store

    /**
     * 绑定同一存储实例，使页面与工具对同一文档的版本检查共享锁。
     * @param scope 目标文档
     * @return 独立作用域仓库
     */
    fun scoped(scope: AgentMemoryScope): AgentMemoryRepository =
        AgentMemoryRepository(store, AgentMemoryScopeSource { scope })

    /**
     * 仅读取笔记标识，不加载正文或枚举私人会话内容。
     * @return 已保存的笔记标识
     */
    fun briefNames(): List<String> = synchronized(lock) {
        store.keys().filter { it.startsWith(STORAGE_KEY_PREFIX + AgentMemoryScope.BRIEF_PREFIX) }
            .mapNotNull { AgentMemoryScope.personal(it.removePrefix(STORAGE_KEY_PREFIX))?.label }
            .sorted()
    }

    /**
     * 整篇提交，先校验版本与容量，避免逐块保存失败只留下文档前半段。
     * @param revision 编辑时读取的版本
     * @param content 目标文档全文
     * @param forget 遗忘时清除历史副本
     * @return 最新快照或冲突及错误信息
     */
    fun saveDocument(revision: String, content: String, forget: Boolean = false): AgentMemoryWriteResult = synchronized(lock) {
        val scope = scopeSource.current()
        val current = try {
            snapshotOf(load(scope))
        } catch (_: Exception) {
            return AgentMemoryWriteResult.Failure(AgentToolErrorCodes.MEMORY_READ_FAILED, "记忆读取失败，未保存。")
        }
        if (current.revision != revision) return AgentMemoryWriteResult.Conflict(current)
        commit(scope, content, forget)
    }

    /** @return 当前主文档最近十个本地版本，按时间倒序排列。 */
    fun history(): List<String> = synchronized(lock) {
        val key = historyKey(scopeSource.current()) ?: return emptyList()
        store.read(key)?.let { kotlinx.serialization.json.Json.decodeFromString<List<String>>(it) }.orEmpty()
    }

    /** @param scope 目标文档
     * @return 主文档专用历史键，不参与记忆工具检索或配额统计
     */
    private fun historyKey(scope: AgentMemoryScope): String? = when (scope) {
        AgentMemoryScope.Global, AgentMemoryScope.Focus, AgentMemoryScope.Rapport -> "mind-history/" + scope.storageKey
        else -> null
    }

    /**
     * 返回当前作用域。
     *
     * @return 当前记忆作用域
     * @author Joker.X
     */
    fun currentScope(): AgentMemoryScope = scopeSource.current()

    /**
     * 读取当前作用域的完整快照。
     *
     * @return 记忆快照
     * @throws AgentMemoryException 存储读取失败时
     * @author Joker.X
     */
    fun snapshot(): AgentMemorySnapshot = synchronized(lock) {
        try {
            snapshotOf(load(scopeSource.current()))
        } catch (failure: Exception) {
            throw AgentMemoryException(AgentToolErrorCodes.MEMORY_READ_FAILED, "记忆读取失败", failure)
        }
    }

    /**
     * 读取记忆。
     *
     * @param section 可选记忆区段，省略时读取整份文档
     * @param query 检索文本，空值表示按行分页
     * @param startLine 起始行号
     * @param maxChars 返回字符上限
     * @return 读取结果
     * @author Joker.X
     */
    fun read(query: String?, startLine: Int, maxChars: Int, section: MemorySection? = null): AgentMemoryReadResult {
        val scope = scopeSource.current()
        val content = try {
            synchronized(lock) { load(scope) }
        } catch (_: Exception) {
            return AgentMemoryReadResult.Failure(AgentToolErrorCodes.MEMORY_READ_FAILED, "记忆读取失败，稍后重试。")
        }
        val snapshot = snapshotOf(content)
        val boundedChars = maxChars.coerceIn(MIN_READ_CHARS, MAX_READ_CHARS)
        val page = if (query.isNullOrBlank() && section == null) {
            page(snapshot, startLine, boundedChars)
        } else {
            search(snapshot, query.orEmpty().trim(), startLine, boundedChars, section)
        }
        return AgentMemoryReadResult.Success(page)
    }

    /**
     * 写入记忆。
     *
     * @param mutation 写入意图
     * @return 写入结果
     * @author Joker.X
     */
    fun write(mutation: AgentMemoryMutation): AgentMemoryWriteResult = synchronized(lock) {
        val scope = scopeSource.current()
        val currentContent = try {
            load(scope)
        } catch (_: Exception) {
            return AgentMemoryWriteResult.Failure(AgentToolErrorCodes.MEMORY_READ_FAILED, "记忆读取失败，本次未写入。")
        }
        val current = snapshotOf(currentContent)
        if (mutation.revision != current.revision) {
            return AgentMemoryWriteResult.Conflict(current)
        }
        val applied = when (mutation) {
            is AgentMemoryMutation.Clear -> Applied.Content("")
            is AgentMemoryMutation.Append -> append(current.content, mutation)
            is AgentMemoryMutation.ReplaceRange -> replaceRange(current.content, mutation)
        }
        return when (applied) {
            is Applied.Invalid -> AgentMemoryWriteResult.Failure(applied.code, applied.message)
            is Applied.Content -> commit(scope, applied.value)
        }
    }

    /**
     * 提交写入并校验容量上限。
     *
     * @param scope 目标作用域
     * @param content 写入后的完整内容
     * @return 写入结果
     * @author Joker.X
     */
    private fun commit(scope: AgentMemoryScope, content: String, forget: Boolean = false): AgentMemoryWriteResult {
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_CONTENT_BYTES) {
            return AgentMemoryWriteResult.Failure(
                AgentToolErrorCodes.MEMORY_TOO_LARGE,
                "记忆超过 " + MAX_CONTENT_BYTES + " 字节上限；替换旧内容而不是继续追加。",
            )
        }
        if (memoryLines(content).size > MAX_LINES) {
            return AgentMemoryWriteResult.Failure(
                AgentToolErrorCodes.MEMORY_LINE_LIMIT,
                "记忆超过 " + MAX_LINES + " 行上限；替换或删除旧段落而不是继续追加。",
            )
        }
        val key = keyOf(scope)
        if (content.isEmpty()) {
            // 空内容不保留存储键：清空后的作用域释放名额，读取结果与从未写入一致。
            try {
                historyKey(scope)?.let(store::remove)
                store.remove(key)
            } catch (_: Exception) {
                return AgentMemoryWriteResult.Failure(AgentToolErrorCodes.MEMORY_WRITE_FAILED, "记忆写入失败，稍后重试。")
            }
            return AgentMemoryWriteResult.Success(snapshotOf(""))
        }
        synchronized(lock) {
            val existed = try {
                store.read(key) != null
            } catch (_: Exception) {
                return AgentMemoryWriteResult.Failure(AgentToolErrorCodes.MEMORY_READ_FAILED, "记忆读取失败，本次未写入。")
            }
            if (!existed) {
                val used = try {
                    store.keys().count { candidate ->
                        candidate.startsWith(STORAGE_KEY_PREFIX) &&
                            candidate.removePrefix(STORAGE_KEY_PREFIX).startsWith("mind/") == scope.storageKey.startsWith("mind/")
                    }
                } catch (_: Exception) {
                    return AgentMemoryWriteResult.Failure(AgentToolErrorCodes.MEMORY_SCOPE_LIMIT, "无法确认记忆作用域数量，本次未写入。")
                }
                if (used >= MAX_SCOPES) {
                    return AgentMemoryWriteResult.Failure(
                        AgentToolErrorCodes.MEMORY_SCOPE_LIMIT,
                        "记忆作用域数量超过 " + MAX_SCOPES + " 个上限；清理不再使用的作用域后再写入。",
                    )
                }
            }
            try {
                historyKey(scope)?.let { historyKey ->
                    val old = load(scope)
                    if (forget) {
                        store.remove(historyKey)
                    } else if (old.isNotBlank() && old != content) {
                        val snapshots = (listOf(old) + history()).distinct().take(10)
                        store.write(historyKey, kotlinx.serialization.json.Json.encodeToString(snapshots))
                    }
                }
                store.write(key, content)
            } catch (_: Exception) {
                return AgentMemoryWriteResult.Failure(AgentToolErrorCodes.MEMORY_WRITE_FAILED, "记忆写入失败，稍后重试。")
            }
        }
        return AgentMemoryWriteResult.Success(snapshotOf(content))
    }

    /**
     * 计算追加后的内容。
     *
     * @param current 当前内容
     * @param mutation 追加意图
     * @return 追加结果
     * @author Joker.X
     */
    private fun append(current: String, mutation: AgentMemoryMutation.Append): Applied {
        if (mutation.content.length > MAX_WRITE_CONTENT_CHARS) {
            return Applied.Invalid(
                AgentToolErrorCodes.MEMORY_CONTENT_TOO_LARGE,
                "单次追加内容超过 " + MAX_WRITE_CONTENT_CHARS + " 字符上限。",
            )
        }
        if (mutation.content.isEmpty()) return Applied.Content(current)
        mutation.section?.let { section ->
            if (mutation.content.lineSequence().any { it.trimStart().startsWith("# ") }) {
                return Applied.Invalid(AgentToolErrorCodes.INVALID_ARGUMENTS, "指定分区时只传正文，子标题使用二级标题。")
            }
            val lines = memoryLines(current).toMutableList()
            val heading = lines.indexOfFirst { it.trimEnd() == section.heading }
            if (heading < 0) {
                lines.add(section.heading)
                lines.add(mutation.content)
            } else {
                val end = (heading + 1 until lines.size).firstOrNull { lines[it].startsWith("# ") } ?: lines.size
                lines.add(end, mutation.content)
            }
            return Applied.Content(lines.joinToString("\n"))
        }
        val updated = if (current.isEmpty()) mutation.content else current.trimEnd('\n') + "\n" + mutation.content
        return Applied.Content(updated)
    }

    /**
     * 计算替换后的内容。
     *
     * @param current 当前内容
     * @param mutation 替换意图
     * @return 替换结果
     * @author Joker.X
     */
    private fun replaceRange(current: String, mutation: AgentMemoryMutation.ReplaceRange): Applied {
        if (mutation.content.length > MAX_WRITE_CONTENT_CHARS) {
            return Applied.Invalid(
                AgentToolErrorCodes.MEMORY_CONTENT_TOO_LARGE,
                "单次写入内容超过 " + MAX_WRITE_CONTENT_CHARS + " 字符上限。",
            )
        }
        val lines = memoryLines(current).toMutableList()
        if (mutation.startLine < 1 || mutation.endLine < mutation.startLine || mutation.endLine > lines.size) {
            return Applied.Invalid(
                AgentToolErrorCodes.MEMORY_RANGE_INVALID,
                "替换行范围无效；重新读取记忆后按当前行号写入。",
            )
        }
        mutation.section?.let { section ->
            val belongs = section.membership(lines)
            // 保留一级标题，防止删除边界导致相邻分区合并。
            if ((mutation.startLine - 1 until mutation.endLine).any { !belongs[it] || lines[it].startsWith("# ") } ||
                mutation.content.lineSequence().any { it.trimStart().startsWith("# ") }
            ) {
                return Applied.Invalid(AgentToolErrorCodes.MEMORY_RANGE_INVALID, "仅允许修改目标分区内的正文。")
            }
        }
        val replacement = memoryLines(mutation.content)
        lines.subList(mutation.startLine - 1, mutation.endLine).clear()
        if (replacement.isNotEmpty()) {
            lines.addAll(mutation.startLine - 1, replacement)
        }
        return Applied.Content(lines.joinToString("\n"))
    }

    /**
     * 按行分页。
     *
     * @param snapshot 记忆快照
     * @param requestedStartLine 请求起始行号
     * @param maxChars 返回字符上限
     * @return 分页结果
     * @author Joker.X
     */
    private fun page(snapshot: AgentMemorySnapshot, requestedStartLine: Int, maxChars: Int): AgentMemoryPage {
        val lines = memoryLines(snapshot.content)
        if (lines.isEmpty()) {
            return AgentMemoryPage(snapshot, "", null, null, hasMore = false, matchedLines = 0)
        }
        val startIndex = (requestedStartLine - 1).coerceIn(0, lines.size)
        if (startIndex >= lines.size) {
            return AgentMemoryPage(snapshot, "", null, null, hasMore = false, matchedLines = 0)
        }
        val output = StringBuilder()
        var endIndex = startIndex
        while (endIndex < lines.size) {
            val rendered = (endIndex + 1).toString() + ": " + lines[endIndex]
            val separatorLength = if (output.isEmpty()) 0 else 1
            if (output.isNotEmpty() && output.length + separatorLength + rendered.length > maxChars) break
            if (output.isNotEmpty()) output.append('\n')
            output.append(rendered.take(maxChars - output.length))
            endIndex++
            if (output.length >= maxChars) break
        }
        return AgentMemoryPage(
            snapshot = snapshot,
            content = output.toString(),
            startLine = startIndex + 1,
            endLine = endIndex,
            hasMore = endIndex < lines.size,
            matchedLines = endIndex - startIndex,
        )
    }

    /**
     * 按检索词返回命中行及其上下文。
     *
     * @param snapshot 记忆快照
     * @param section 检索和上下文共同遵守的分区限制
     * @param query 检索词
     * @param startLine 首个允许返回的行号，按原文从 1 开始
     * @param maxChars 返回字符上限
     * @return 检索结果
     * @author Joker.X
     */
    private fun search(snapshot: AgentMemorySnapshot, query: String, startLine: Int, maxChars: Int, section: MemorySection?): AgentMemoryPage {
        val lines = memoryLines(snapshot.content)
        // 上一页可能在命中行之前的上下文处截断，按原文行号跳过已返回内容。
        val first = startLine.coerceAtLeast(1) - 1
        val membership = section?.membership(lines)
        val matched = lines.indices.filter { index ->
            membership?.get(index) != false && lines[index].contains(query, ignoreCase = true)
        }
        val included = linkedSetOf<Int>()
        matched.forEach { index ->
            for (candidate in (index - SEARCH_CONTEXT_LINES)..(index + SEARCH_CONTEXT_LINES)) {
                if (candidate >= first && candidate in lines.indices && membership?.get(candidate) != false) included += candidate
            }
        }
        val output = StringBuilder()
        var lastIncluded: Int? = null
        var renderedCount = 0
        for (index in included) {
            val rendered = (index + 1).toString() + ": " + lines[index]
            val gap = when {
                output.isEmpty() -> ""
                lastIncluded != null && index > lastIncluded + 1 -> "\n…\n"
                else -> "\n"
            }
            if (output.isNotEmpty() && output.length + gap.length + rendered.length > maxChars) break
            output.append(gap).append(rendered.take((maxChars - output.length - gap.length).coerceAtLeast(0)))
            lastIncluded = index
            renderedCount++
            if (output.length >= maxChars) break
        }
        return AgentMemoryPage(
            snapshot = snapshot,
            content = output.toString(),
            startLine = included.firstOrNull()?.plus(1),
            endLine = lastIncluded?.plus(1),
            hasMore = renderedCount < included.size,
            matchedLines = matched.size,
        )
    }

    /**
     * 读取作用域内容。
     *
     * @param scope 目标作用域
     * @return 记忆内容
     * @author Joker.X
     */
    private fun load(scope: AgentMemoryScope): String = store.read(keyOf(scope)).orEmpty()

    /**
     * 计算存储键。
     *
     * @param scope 目标作用域
     * @return 存储键
     * @author Joker.X
     */
    private fun keyOf(scope: AgentMemoryScope): String = STORAGE_KEY_PREFIX + scope.storageKey

    /**
     * 构造记忆快照。
     *
     * @param content 记忆内容
     * @return 记忆快照
     * @author Joker.X
     */
    private fun snapshotOf(content: String): AgentMemorySnapshot {
        val bytes = content.toByteArray(Charsets.UTF_8)
        return AgentMemorySnapshot(
            content = content,
            revision = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) },
            byteSize = bytes.size,
            lineCount = memoryLines(content).size,
        )
    }

    /**
     * 拆分记忆文本为行。
     *
     * @return 行列表，空内容返回空列表
     * @author Joker.X
     */
    private fun memoryLines(content: String): List<String> =
        if (content.isEmpty()) emptyList() else content.split('\n')

    /** 写入中间结果。 */
    private sealed interface Applied {

        /**
         * 校验通过的内容。
         *
         * @param value 写入后的完整内容
         * @author Joker.X
         */
        data class Content(val value: String) : Applied

        /**
         * 校验失败。
         *
         * @param code 失败原因码
         * @param message 失败说明
         * @author Joker.X
         */
        data class Invalid(val code: String, val message: String) : Applied
    }

    /** 存储键前缀、容量上限与读取默认值。 */
    companion object {

        /** 存储键前缀，与其它键值存储隔离。 */
        const val STORAGE_KEY_PREFIX = "agent-memory/"

        /** 单作用域内容字节上限。 */
        const val MAX_CONTENT_BYTES = 64 * 1024

        /** 单作用域行数上限。 */
        const val MAX_LINES = 2_000

        /** 单次写入内容字符上限，与工具 Schema 一致。 */
        const val MAX_WRITE_CONTENT_CHARS = 3_500

        /** 已写入作用域数量上限。 */
        const val MAX_SCOPES = 16

        /** 默认读取字符数。 */
        const val DEFAULT_READ_CHARS = 12_000

        /** 读取字符数上限。 */
        const val MAX_READ_CHARS = 32_000

        /** 读取字符数下限。 */
        const val MIN_READ_CHARS = 1

        /** 检索上下文行数。 */
        const val SEARCH_CONTEXT_LINES = 1
    }
}

/**
 * 记忆存储异常。
 *
 * 承载稳定的失败原因码，供仓库层转换为结构化结果；异常文本不包含记忆内容。
 *
 * @param code 失败原因码
 * @param message 失败说明
 * @param cause 底层异常
 * @author Joker.X
 */
internal class AgentMemoryException(
    val code: String,
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)
