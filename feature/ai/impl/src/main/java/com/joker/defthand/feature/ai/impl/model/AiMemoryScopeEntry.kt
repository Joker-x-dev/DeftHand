package com.joker.defthand.feature.ai.impl.model

/**
 * 记忆作用域分组。
 *
 * 与可编辑的记忆作用域一一对应，用于页面按分组展示条目。
 *
 * @author Joker.X
 */
internal enum class AiMemoryScopeKind {

    /** 全局作用域，跨会话共享。 */
    GLOBAL,

    /** 当前关注和互动偏好。 */
    PERSONAL,

    /** 单篇探索笔记。 */
    BRIEF,

    /** 会话作用域，只属于单个对话。 */
    SESSION,

    /** 命名空间作用域，隔离独立的记忆集合。 */
    NAMESPACE,
}

/**
 * 记忆条目。
 *
 * 承载一个作用域的完整记忆文本与规模信息，供页面展示、预览与编辑使用。作用域标识
 * [storageKey] 与记忆仓库的作用域键一致，是页面选中与操作的唯一标识。
 *
 * @param storageKey 作用域标识
 * @param kind 作用域分组
 * @param label 作用域名称，全局作用域为固定名，会话与命名空间为对应标识名
 * @param content 记忆文本
 * @param byteSize 记忆文本的 UTF-8 字节数
 * @param history 本地历史版本
 * @param lineCount 记忆文本行数
 * @author Joker.X
 */
internal data class AiMemoryScopeEntry(
    val storageKey: String,
    val kind: AiMemoryScopeKind,
    val label: String,
    val content: String,
    val byteSize: Int,
    val lineCount: Int,
    val history: List<String> = emptyList(),
)
