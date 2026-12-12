package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

/**
 * 记忆存储后端。
 *
 * 只负责按存储键读写整段记忆文本，不承担作用域语义、版本校验与容量上限：这些规则由
 * [AgentMemoryRepository] 统一实施，使不同后端表现一致。键由作用域生成，调用方不得传入任意键。
 *
 * @author Joker.X
 */
internal interface AgentMemoryStore {

    /**
     * 读取一段记忆。
     *
     * @param key 存储键
     * @return 记忆内容，未写入时为 null
     * @author Joker.X
     */
    fun read(key: String): String?

    /**
     * 写入一段记忆。
     *
     * @param key 存储键
     * @param content 记忆内容
     * @author Joker.X
     */
    fun write(key: String, content: String)

    /**
     * 删除一段记忆。
     *
     * @param key 存储键
     * @author Joker.X
     */
    fun remove(key: String)

    /**
     * 列出已写入的存储键。
     *
     * @return 存储键列表
     * @author Joker.X
     */
    fun keys(): List<String>
}
