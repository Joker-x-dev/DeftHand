package com.joker.defthand.feature.ai.impl.runtime.browser

import android.content.Context
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import com.joker.defthand.feature.ai.api.model.AiBrowserSessionKeys
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 浏览器会话登记表。
 *
 * 会话按会话键隔离：Agent 运行时使用当前对话标识，手动浏览使用 [MANUAL_SESSION_KEY]，
 * 两者互不可见。同一键内 Agent 工具与浏览器页面复用同一个 WebView，读到的就是同一页面。
 *
 * 键到会话的映射与回收规则由 [BrowserSessionStore] 承担：超过 [IDLE_TIMEOUT_MILLIS] 未被使用
 * 且未挂载的会话会被回收，会话总数超过 [MAX_SESSIONS] 时淘汰未挂载的旧会话，
 * 因此常驻 WebView 不会无限增长。页面挂载期间不会被回收。
 *
 * @author Joker.X
 */
internal object BrowserSessionRegistry {

    /** 手动浏览会话键，与对话会话互不共享。 */
    const val MANUAL_SESSION_KEY = AiBrowserSessionKeys.MANUAL

    /** 空闲回收阈值。 */
    const val IDLE_TIMEOUT_MILLIS = 5 * 60 * 1000L

    /** 同时保留的会话上限。 */
    const val MAX_SESSIONS = 8

    /** 数据清理标记，清理期间拒绝重复触发。 */
    private val clearingData = AtomicBoolean(false)

    /** 会话表。 */
    private val store = BrowserSessionStore(
        maxSessions = MAX_SESSIONS,
        idleTimeoutMillis = IDLE_TIMEOUT_MILLIS,
        create = { key -> PendingSession(key) },
        dispose = { pending -> pending.session?.close() },
        lastActiveAt = { pending -> pending.session?.lastActiveAt ?: 0L },
        attached = { pending -> pending.session?.attached == true },
        touch = { pending -> pending.session?.touch() },
    )

    /**
     * 尚未创建 WebView 的会话槽位。
     *
     * 会话对象在首次读取时才构造，使容量与空闲判定不依赖 Android 上下文。
     *
     * @param key 会话键
     * @author Joker.X
     */
    private class PendingSession(val key: String) {

        /** 真实会话，首次访问时创建。 */
        var session: AgentBrowserSession? = null
    }

    /**
     * 获取或创建会话。
     *
     * @param appContext 应用上下文
     * @param key 会话键，默认手动浏览会话
     * @return 会话
     * @author Joker.X
     */
    fun session(appContext: Context, key: String = MANUAL_SESSION_KEY): AgentBrowserSession {
        val pending = store.acquire(key)
        pending.session?.let { existing ->
            existing.touch()
            return existing
        }
        return synchronized(pending) {
            pending.session ?: AgentBrowserSession(appContext.applicationContext)
                .also { created -> pending.session = created }
        }
    }

    /**
     * 读取已存在的会话。
     *
     * @param key 会话键，默认手动浏览会话
     * @return 会话，尚未创建时为 null
     * @author Joker.X
     */
    fun peek(key: String = MANUAL_SESSION_KEY): AgentBrowserSession? = store.peek(key)?.session

    /**
     * 关闭并移除会话。
     *
     * @param key 会话键，默认手动浏览会话
     * @author Joker.X
     */
    fun closeSession(key: String = MANUAL_SESSION_KEY) {
        store.remove(key)
    }

    /**
     * 把指定会话的页面挂到容器。
     *
     * @param container 宿主容器
     * @param hostContext 宿主上下文
     * @param appContext 应用上下文
     * @param key 会话键，默认手动浏览会话
     * @author Joker.X
     */
    fun attach(
        container: ViewGroup,
        hostContext: Context,
        appContext: Context,
        key: String = MANUAL_SESSION_KEY,
    ) {
        session(appContext, key).attach(container, hostContext)
    }

    /**
     * 从容器解绑指定会话的页面。
     *
     * @param container 宿主容器
     * @param key 会话键，默认手动浏览会话
     * @author Joker.X
     */
    fun detach(container: ViewGroup, key: String = MANUAL_SESSION_KEY) {
        peek(key)?.detach(container)
    }

    /**
     * 回收空闲会话。
     *
     * 只回收超过空闲阈值且未挂载的会话；最近使用中的会话保留。
     *
     * @param now 当前时间毫秒
     * @return 被回收的会话数量
     * @author Joker.X
     */
    fun releaseIdlePages(now: Long = System.currentTimeMillis()): Int =
        store.releaseIdle(now)

    /**
     * 清除所有会话的浏览数据。
     *
     * 先逐会话停止并重置页面，再在主线程清理 WebView 缓存、WebStorage 与 Cookie。
     * 会话键保留，页面在本地数据清理完成后可重新加载；清理进行中重复调用直接失败。
     *
     * @param appContext 应用上下文
     * @return 清理结果
     * @author Joker.X
     */
    suspend fun clearSharedBrowsingData(appContext: Context): Result<Unit> {
        if (!clearingData.compareAndSet(false, true)) {
            return Result.failure(IllegalStateException("浏览数据正在清理"))
        }
        return try {
            runCatching {
                withContext(Dispatchers.IO) {
                    store.values().mapNotNull { pending -> pending.session }
                        .forEach { session -> session.resetPage() }
                }
                withContext(Dispatchers.Main) {
                    clearWebViewData(appContext.applicationContext)
                }
            }
        } finally {
            clearingData.set(false)
        }
    }

    /** 关闭全部会话。 */
    fun closeAll() {
        store.clear()
    }

    /**
     * 清理 WebView 缓存、本地存储与 Cookie。
     *
     * @param appContext 应用上下文
     * @author Joker.X
     */
    private fun clearWebViewData(appContext: Context) {
        val cacheCleaner = WebView(appContext)
        try {
            cacheCleaner.clearCache(true)
        } finally {
            cacheCleaner.destroy()
        }
        WebStorage.getInstance().deleteAllData()
        val flushed = CountDownLatch(1)
        CookieManager.getInstance().removeAllCookies { flushed.countDown() }
        CookieManager.getInstance().flush()
        flushed.await(COOKIE_FLUSH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    /** Cookie 落盘等待上限。 */
    private const val COOKIE_FLUSH_TIMEOUT_SECONDS = 5L
}
