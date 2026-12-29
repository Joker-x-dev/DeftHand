package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.model.RuleA11yEventLogEntry
import com.joker.defthand.feature.rule.api.repository.RuleLogRecorderRegistry


/**
 * 无障碍事件日志缓冲。
 *
 * 事件回调频率极高，直接逐条落库会拖慢匹配，因此先在内存攒批再写入数据库。
 * 攒够一批或顶层应用切回本应用时落库，后者保证打开日志页面能立刻看到记录。
 *
 * @author Joker.X
 */
object A11yEventLogBuffer {

    private const val BATCH_SIZE = 32
    private const val TEXT_LIMIT = 120

    private val buffer = mutableListOf<RuleA11yEventLogEntry>()

    private val listeners = CopyOnWriteArrayList<(RuleA11yEventLogEntry) -> Unit>()

    /** 是否存在实时事件订阅者，事件服务悬浮窗开启时才有。 */
    val hasListeners: Boolean
        get() = listeners.isNotEmpty()

    /**
     * 订阅实时事件，用于事件服务悬浮窗展示。
     *
     * @param listener 事件回调，运行在无障碍事件线程
     * @author Joker.X
     */
    fun addListener(listener: (RuleA11yEventLogEntry) -> Unit) {
        listeners.addIfAbsent(listener)
    }

    /**
     * 取消实时事件订阅。
     *
     * @param listener 事件回调
     * @author Joker.X
     */
    fun removeListener(listener: (RuleA11yEventLogEntry) -> Unit) {
        listeners.remove(listener)
    }

    /**
     * 追加一条事件日志，攒够一批时自动落库。
     *
     * 实时事件订阅者始终收到事件，落库则受「记录事件」开关控制；
     * 本应用自身产生的事件会被过滤，避免事件悬浮窗被自身界面刷新刷屏。
     *
     * @param eventType 事件类型
     * @param appId 事件来源应用包名
     * @param className 事件节点类名
     * @param desc 事件内容描述
     * @param liveOnly 是否只向实时窗口分发
     * @param text 事件文本片段列表，每段超长会被截断
     * @author Joker.X
     */
    fun add(eventType: Int, appId: String, className: String?, desc: String?, text: List<String>, liveOnly: Boolean) {
        if (appId == AppRuntimeContext.application.packageName) return
        val entry = RuleA11yEventLogEntry(
            eventType = eventType,
            appId = appId,
            className = className,
            desc = desc?.take(TEXT_LIMIT),
            text = text.map { it.take(TEXT_LIMIT) },
            ctime = System.currentTimeMillis(),
        )
        listeners.forEach { runCatching { it(entry) } }
        // 独立事件浮窗只分发内存事件，不启动历史记录。
        val settings = RuleSettingsState.storeFlow.value
        if (liveOnly || !settings.enableAutomator || !settings.enableA11yEventLog) return
        synchronized(buffer) {
            buffer.add(entry)
            if (buffer.size < BATCH_SIZE) return
        }
        flush()
    }

    /**
     * 立即落库当前缓冲。
     *
     * @author Joker.X
     */
    fun flush() {
        val logs = synchronized(buffer) {
            if (buffer.isEmpty()) return
            buffer.toList().also { buffer.clear() }
        }
        appScope.launch(Dispatchers.IO) {
            runCatching { RuleLogRecorderRegistry.recorder?.recordA11yEvents(logs) }
        }
    }
}
