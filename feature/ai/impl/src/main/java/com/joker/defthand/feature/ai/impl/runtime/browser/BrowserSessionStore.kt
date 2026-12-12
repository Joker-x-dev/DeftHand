package com.joker.defthand.feature.ai.impl.runtime.browser

/**
 * 按会话键复用的条目表。
 *
 * 只负责键到条目的映射与生命周期判定，不接触 WebView 与 Android API：
 * 同一个键始终返回同一个条目，不同键互不共享；条目总数超过 [maxSessions] 时按最后使用时间淘汰，
 * 超过 [idleTimeoutMillis] 未使用且未挂载的条目由 [releaseIdle] 回收。
 * 挂载中的条目不会被淘汰，避免用户正在查看的页面被回收。
 *
 * @param maxSessions 同时保留的条目上限
 * @param idleTimeoutMillis 空闲回收阈值毫秒数
 * @param create 按会话键创建条目
 * @param dispose 关闭并释放条目
 * @param lastActiveAt 读取条目最后使用时间
 * @param attached 条目是否处于挂载状态
 * @param touch 记录一次使用时间
 * @author Joker.X
 */
internal class BrowserSessionStore<S : Any>(
    private val maxSessions: Int,
    private val idleTimeoutMillis: Long,
    private val create: (String) -> S,
    private val dispose: (S) -> Unit,
    private val lastActiveAt: (S) -> Long,
    private val attached: (S) -> Boolean,
    private val touch: (S) -> Unit = {},
) {

    /** 会话键到条目的映射。 */
    private val entries = java.util.concurrent.ConcurrentHashMap<String, S>()

    /** 当前保留的条目数量。 */
    val size: Int get() = entries.size

    /**
     * 获取或创建条目。
     *
     * @param key 会话键
     * @return 该键对应的条目
     * @author Joker.X
     */
    fun acquire(key: String): S {
        val sessionKey = normalizeKey(key)
        entries[sessionKey]?.let { existing ->
            touch(existing)
            return existing
        }
        val created = entries.getOrPut(sessionKey) { create(sessionKey) }
        if (!attached(created)) trim(retain = sessionKey)
        return created
    }

    /**
     * 读取已存在的条目。
     *
     * @param key 会话键
     * @return 条目，尚未创建时为 null
     * @author Joker.X
     */
    fun peek(key: String): S? = entries[normalizeKey(key)]

    /**
     * 移除并释放条目。
     *
     * @param key 会话键
     * @return 被移除的条目，不存在时为 null
     * @author Joker.X
     */
    fun remove(key: String): S? = entries.remove(normalizeKey(key))?.also(dispose)

    /** 当前全部会话键。 */
    fun keys(): List<String> = entries.keys.toList()

    /** 当前全部条目。 */
    fun values(): List<S> = entries.values.toList()

    /**
     * 回收空闲条目。
     *
     * @param now 当前时间毫秒
     * @return 被回收的条目数量
     * @author Joker.X
     */
    fun releaseIdle(now: Long = System.currentTimeMillis()): Int {
        var released = 0
        entries.entries.toList().forEach { (key, item) ->
            if (attached(item)) return@forEach
            if (now - lastActiveAt(item) < idleTimeoutMillis) return@forEach
            if (entries.remove(key, item)) {
                dispose(item)
                released++
            }
        }
        return released
    }

    /** 释放全部条目。 */
    fun clear() {
        keys().forEach { key -> remove(key) }
    }

    /**
     * 按最后使用时间淘汰未挂载的旧条目。
     *
     * @param retain 本次需要保留的会话键
     * @author Joker.X
     */
    private fun trim(retain: String) {
        val excess = entries.size - maxSessions
        if (excess <= 0) return
        entries.entries
            .asSequence()
            .filter { (key, item) -> key != retain && !attached(item) }
            .sortedBy { (_, item) -> lastActiveAt(item) }
            .take(excess)
            .map { (key) -> key }
            .toList()
            .forEach { key -> entries.remove(key)?.let(dispose) }
    }

    /**
     * 归一化会话键。
     *
     * @param key 原始会话键
     * @return 去空白后的会话键，空白时回落到手动浏览会话
     * @author Joker.X
     */
    private fun normalizeKey(key: String): String =
        key.trim().takeIf { value -> value.isNotEmpty() } ?: BrowserSessionRegistry.MANUAL_SESSION_KEY
}
