package com.joker.defthand.feature.ai.impl.preview

import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeEntry
import com.joker.defthand.feature.ai.impl.model.AiMemoryScopeKind

/**
 * 记忆管理页的静态预览数据。
 *
 * 覆盖全局、会话与命名空间三个作用域，供页面与组件预览共用。
 *
 * @author Joker.X
 */
internal object AiMemoryPreviewData {

    /** 预览用全局记忆文本。 */
    const val GLOBAL_CONTENT = "偏好：先给结论，再补充依据。\n约定：中文回复，代码注释保持一致。"

    /** 预览用会话记忆文本。 */
    const val SESSION_CONTENT = "本次对话：排查首页卡顿，已确认主线程存在磁盘读取。"

    /** 预览用命名空间记忆文本。 */
    const val NAMESPACE_CONTENT = "项目约定：提交前运行 git diff --check。"

    /**
     * 构造预览用记忆条目。
     *
     * @param storageKey 作用域标识
     * @param kind 作用域分组
     * @param label 作用域名称
     * @param content 记忆文本
     * @return 规模信息与文本一致的预览条目
     * @author Joker.X
     */
    fun entry(
        storageKey: String,
        kind: AiMemoryScopeKind,
        label: String,
        content: String,
    ): AiMemoryScopeEntry = AiMemoryScopeEntry(
        storageKey = storageKey,
        kind = kind,
        label = label,
        content = content,
        byteSize = content.toByteArray(Charsets.UTF_8).size,
        lineCount = if (content.isEmpty()) 0 else content.split('\n').size,
    )

    /** 预览用全局记忆条目。 */
    val globalEntry: AiMemoryScopeEntry = entry(
        storageKey = "global",
        kind = AiMemoryScopeKind.GLOBAL,
        label = "global",
        content = GLOBAL_CONTENT,
    )

    /** 预览用会话记忆条目。 */
    val sessionEntry: AiMemoryScopeEntry = entry(
        storageKey = "session/preview-session",
        kind = AiMemoryScopeKind.SESSION,
        label = "preview-session",
        content = SESSION_CONTENT,
    )

    /** 预览用命名空间记忆条目。 */
    val namespaceEntry: AiMemoryScopeEntry = entry(
        storageKey = "namespace/preview-name",
        kind = AiMemoryScopeKind.NAMESPACE,
        label = "preview-name",
        content = NAMESPACE_CONTENT,
    )

    /** 预览用完整条目列表。 */
    val entries: List<AiMemoryScopeEntry> = listOf(globalEntry, sessionEntry, namespaceEntry)

    /** 预览用空白的全局条目。 */
    val emptyEntry: AiMemoryScopeEntry = entry(
        storageKey = "global",
        kind = AiMemoryScopeKind.GLOBAL,
        label = "global",
        content = "",
    )

    /** 预览用未保存草稿：在全局记忆后追加一行。 */
    val editingDraft: String = GLOBAL_CONTENT + "\n补充：遇到不确定的事实先询问用户。"
}
