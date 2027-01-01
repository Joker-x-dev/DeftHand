package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.core.foundation.util.storage.MMKVUtils

/**
 * 基于 MMKV 的记忆存储后端。
 *
 * 复用应用既有的键值存储设施，使用独立的命名实例与工具前缀，不与应用设置、无障碍配置等键空间重叠。
 * MMKV 在应用启动阶段初始化，读取与写入都不涉及网络与数据库。
 *
 * @author Joker.X
 */
internal class MmkvAgentMemoryStore : AgentMemoryStore {

    /** 记忆键值实例。 */
    private val keyValue
        get() = MMKVUtils.getInstance(STORE_NAME)

    /**
     * 读取一段记忆。
     *
     * @param key 存储键
     * @return 记忆内容，未写入时为 null
     * @author Joker.X
     */
    override fun read(key: String): String? = keyValue.decodeString(key, null)
        ?: if (key == rapportKey) MindMarkdownStructuredCodec.defaultRapportSkeleton() else null

    /** 空字符串标记用户主动清空，避免下一次加载恢复示例。 */
    private val rapportKey = AgentMemoryRepository.STORAGE_KEY_PREFIX + AgentMemoryScope.Rapport.storageKey

    /**
     * 写入一段记忆。
     *
     * @param key 存储键
     * @param content 记忆内容
     * @author Joker.X
     */
    override fun write(key: String, content: String) {
        check(keyValue.encode(key, content)) { "记忆写入失败" }
    }

    /**
     * 删除一段记忆。
     *
     * @param key 存储键
     * @author Joker.X
     */
    override fun remove(key: String) {
        if (key == rapportKey) write(key, "") else keyValue.removeValueForKey(key)
    }

    /**
     * 列出已写入的存储键。
     *
     * @return 存储键列表
     * @author Joker.X
     */
    override fun keys(): List<String> = keyValue.allKeys()?.toList().orEmpty()

    private companion object {

        /** 记忆键值实例名。 */
        const val STORE_NAME = "agent_memory"
    }
}
