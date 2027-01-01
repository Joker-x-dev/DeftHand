package com.joker.defthand.feature.rule.impl.runtime.engine

import com.joker.defthand.core.permission.CapabilityState
import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.api.model.ActionPerformer
import com.joker.defthand.feature.rule.api.model.AppRule
import com.joker.defthand.feature.rule.api.model.ResolvedRule
import com.joker.defthand.feature.rule.api.model.RuleStatus
import com.joker.defthand.feature.rule.api.model.TopActivity
import com.joker.defthand.feature.rule.impl.runtime.privilege.RulePrivilegeHooks
import com.joker.defthand.feature.rule.api.base.RuleToast
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.core.foundation.util.log.AppLogger
import java.util.concurrent.Executors
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.getAndUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import com.joker.defthand.core.accessibility.A11yRuntime
import com.joker.defthand.core.accessibility.setGeneratedTime
import com.joker.defthand.core.accessibility.A11yEvent
import com.joker.defthand.core.accessibility.CONTENT_CHANGED
import com.joker.defthand.core.accessibility.AppVisibilityTracker
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import com.joker.defthand.core.accessibility.STATE_CHANGED
import com.joker.defthand.core.accessibility.isUseful
import com.joker.defthand.feature.rule.api.model.lastTriggerTime
import com.joker.defthand.feature.rule.api.model.appChangeTime
import com.joker.defthand.feature.rule.api.model.imeAppId
import com.joker.defthand.feature.rule.api.model.SYSTEM_UI_APP_ID

/** 事件消费线程，保证事件顺序处理。 */
private val eventDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

/** 查询线程，保证同一时刻只有一轮规则匹配。 */
private val queryDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

/** 延迟任务线程，承载匹配延迟与执行延迟。 */
private val actionDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

/**
 * 无障碍规则引擎。
 *
 * 事件到达后经过筛选进入队列，由单线程消费并更新顶层活动，随后在查询线程按优先级遍历
 * 当前应用的规则；命中后执行动作、记录触发并安排下一轮查询。
 *
 * @param service 所属执行通道
 * @author Joker.X
 */
class A11yRuleEngine(private val service: A11yCommonImpl) {

    private val a11yContext = A11yContext(getRoot = { safeActiveWindow })
    /** 每个异步执行边界读取当前开关，不缓存调度时的许可。 */
    private val gate = RuleExecutionGate(
        settings = { RuleSettingsState.storeFlow.value },
        effective = {
            val current = RuleSettingsState.storeFlow.value
            // 无障碍由多个功能共享，不能在高级通道掉线后接管规则操作。
            current.automatorMode == service.channel.value && A11yRuntime.isEffective(service) &&
                rulePermissionMode(current.useAutomation).required.all(CapabilityState::isGranted)
        },
        hasRules = {
            val summary = RuleSubscriptionState.ruleSummaryFlow.value
            summary.globalRules.isNotEmpty() || summary.appIdToRules.isNotEmpty()
        },
        blocked = { currentAppBlocked },
    )
    /** 调试只读已连接的窗口宿主，自动化通道仅在无系统宿主时补位，避免双通道重复上报。 */
    private val isInspectionSource: Boolean
        get() = (A11yRuntime.windowHost ?: uiAutomationFlow.value) === service

    private val hasOthersService get() = A11yRuntime.hasOtherChannel(service)

    /** 服务刚连接时的处理。 */
    fun onA11yConnected() {
        if (RuleSettingsState.storeFlow.value.enableAutomator) {
            startQueryJob(byForced = true)
        }
    }

    /** 亮屏后的处理。 */
    fun onScreenForcedActive() {
        if (!gate.eventsEnabled) return
        A11yState.onScreenForcedActive()
        startQueryJob()
    }

    /** 当前活跃窗口根节点。 */
    private val safeActiveWindow: AccessibilityNodeInfo?
        get() = gate.ifMatching {
            try {
                service.windowNodeInfo?.setGeneratedTime()
            } catch (e: Throwable) {
                AppLogger.d("读取活跃窗口失败", e)
                null
            }.apply {
                a11yContext.rootCache.value = this
            }
        }

    private val safeActiveWindowAppId: String?
        get() = safeActiveWindow?.packageName?.toString()

    private val scope get() = service.scope

    @Volatile
    private var latestStateEvent: A11yEvent? = null
    private var lastContentEventTime = 0L
    private var lastEventTime = 0L
    private val eventDeque = ArrayDeque<A11yEvent>()

    /**
     * 记录无障碍事件日志。
     *
     * 事件日志只用于排查；「记录事件」开关关闭且没有实时订阅者时不产生任何开销。
     *
     * @param event 无障碍事件
     * @param liveOnly 仅分发给实时窗口，禁止写入历史
     * @author Joker.X
     */
    private fun recordA11yEventLog(event: AccessibilityEvent, liveOnly: Boolean = false) {
        if (!RuleSettingsState.storeFlow.value.enableA11yEventLog &&
            !A11yEventLogBuffer.hasListeners
        ) {
            return
        }
        A11yEventLogBuffer.add(
            eventType = event.eventType,
            appId = event.packageName?.toString().orEmpty(),
            className = event.className?.toString(),
            desc = event.contentDescription?.toString(),
            text = event.text?.map { it.toString() }.orEmpty(),
            liveOnly = liveOnly,
        )
    }

    /**
     * 处理无障碍事件。
     *
     * @param event 系统事件
     * @author Joker.X
     */
    fun onA11yEvent(event: AccessibilityEvent?) {
        if (!event.isUseful()) return
        // getDisplayId 从 Android 13 起才可用，低版本只能接收默认屏幕事件
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            event.displayId != Display.DEFAULT_DISPLAY
        ) {
            return
        }
        val eventAppId = event.packageName?.toString().orEmpty()
        if (!gate.eventsEnabled) {
            // 调试窗口只消费已连接通道的事件，禁止进入截图、查询与动作队列。
            val settings = RuleSettingsState.storeFlow.value
            if (settings.enableAutomator || !isInspectionSource) return
            if (settings.enableEventService && A11yEventLogBuffer.hasListeners) recordA11yEventLog(event, liveOnly = true)
            if (settings.enableActivityService && event.eventType == STATE_CHANGED &&
                eventAppId != AppRuntimeContext.application.packageName
            ) {
                // 系统回调结束后事件会被回收，仅保留不可变的包名与类名。
                val name = event.className.toString()
                scope.launch(eventDispatcher) {
                    if (!isActivity(eventAppId, name)) return@launch
                    val current = RuleSettingsState.storeFlow.value
                    if (!current.enableAutomator &&
                        current.enableActivityService && isInspectionSource
                    ) {
                        ActivityInspection.publish(TopActivity(eventAppId, name))
                    }
                }
            }
            return
        }
        recordA11yEventLog(event)
        val eventBlocked = isAppBlocked(eventAppId)
        if (!eventBlocked) {
            onA11yFeatEvent(event)
        }
        if (event.eventType == CONTENT_CHANGED) {
            if (!isScreenInteractive) return
            if (event.packageName == SYSTEM_UI_APP_ID && event.packageName != currentTopActivity.appId) {
                return
            }
        }
        if (event.packageName == imeAppId && currentTopActivity.appId != imeAppId) {
            if (event.recordCount == 0 && event.action == 0 && !event.isFullScreen) return
        }
        // 丢弃本应用自身事件，顶层活动由界面可见性单独维护
        if (
            (event.eventType == CONTENT_CHANGED || !AppVisibilityTracker.isVisible) &&
            event.packageName == AppRuntimeContext.application.packageName
        ) {
            return
        }
        if (event.eventTime < lastEventTime) return
        val now = System.currentTimeMillis()
        if (event.eventType == CONTENT_CHANGED) {
            if (!gate.matchingEnabled) return
            if (
                now - lastContentEventTime < 100 &&
                now - appChangeTime > 5000 &&
                now - lastTriggerTime > 3000
            ) {
                return
            }
            lastContentEventTime = now
        }
        // 事件源节点只在查询线程读取，主线程不发起跨进程无障碍查询，
        // 避免与输入法等待 InputConnection 形成互相阻塞。
        val a11yEvent = A11yEvent(
            type = event.eventType,
            time = now,
            appId = eventAppId,
            name = event.className.toString(),
            source = null,
        )
        lastEventTime = event.eventTime
        if (event.eventType == STATE_CHANGED) {
            latestStateEvent = a11yEvent
        }
        synchronized(eventDeque) { eventDeque.addLast(a11yEvent) }
        scope.launch(eventDispatcher) { consumeEvent(a11yEvent) }
    }

    private val queryEvents = mutableListOf<A11yEvent>()

    /**
     * 消费事件并更新顶层活动。
     *
     * @param headEvent 队列头部事件
     * @author Joker.X
     */
    private suspend fun consumeEvent(headEvent: A11yEvent) {
        val consumedEvents = synchronized(eventDeque) {
            if (eventDeque.firstOrNull() !== headEvent) return
            eventDeque.filter { it.sameAs(headEvent) }.apply {
                repeat(size) { eventDeque.removeFirst() }
            }
        }
        if (!gate.eventsEnabled) return
        val latestEvent = consumedEvents.last()
        if (isAppBlocked(latestEvent.appId)) {
            // 局部关闭只更新窗口元数据，不读取节点、不执行动作
            if (latestEvent.type == STATE_CHANGED && isActivity(latestEvent.appId, latestEvent.name)) {
                A11yState.updateTopActivity(latestEvent.appId, latestEvent.name)
            }
            return
        }
        if (!gate.matchingEnabled) {
            // 匹配关闭时界面记录只依赖合法的窗口切换元数据，不查询输入法或活动窗口节点。
            if (latestEvent.type == STATE_CHANGED && isActivity(latestEvent.appId, latestEvent.name)) {
                A11yState.updateTopActivity(latestEvent.appId, latestEvent.name)
            }
            return
        }
        val evAppId = latestEvent.appId
        val evActivityId = latestEvent.name
        val oldAppId = currentTopActivity.appId
        val rightAppId = if (oldAppId == evAppId) evAppId else getTimeoutAppId() ?: return
        if (rightAppId == evAppId) {
            if (latestEvent.type == STATE_CHANGED) {
                A11yState.withTopActivityLock {
                    if (isActivity(evAppId, evActivityId)) {
                        A11yState.updateTopActivity(evAppId, evActivityId)
                    }
                }
            }
        }
        if (rightAppId != currentTopActivity.appId) {
            A11yState.withTopActivityLock {
                val topCpn = RulePrivilegeHooks.topCpn()
                if (topCpn?.packageName == rightAppId) {
                    A11yState.updateTopActivity(topCpn.packageName, topCpn.className)
                } else {
                    A11yState.updateTopActivity(rightAppId, null)
                }
            }
        }
        val activityRule = activityRuleFlow.value
        if (evAppId != rightAppId || activityRule.skipConsumeEvent) return
        if (!gate.matchingEnabled) return
        synchronized(queryEvents) { queryEvents.addAll(consumedEvents) }
        a11yContext.interruptKey++
        startQueryJob(byEvent = latestEvent)
    }

    private var lastGetAppIdTime = 0L
    private var lastAppId: String? = null

    /**
     * 带超时的顶层应用读取。
     *
     * 部分应用读取活跃窗口耗时较长，超时后回退到特权服务的任务栈查询。
     *
     * @return 顶层应用包名
     * @author Joker.X
     */
    private suspend fun getTimeoutAppId(): String? {
        if (lastAppId != null && System.currentTimeMillis() - lastGetAppIdTime <= 100) {
            return lastAppId
        }
        lastAppId = withTimeoutOrNull(100.milliseconds) {
            runInterruptible(Dispatchers.IO) { safeActiveWindowAppId }
        } ?: RulePrivilegeHooks.topCpn()?.packageName
        lastGetAppIdTime = System.currentTimeMillis()
        return lastAppId
    }

    /**
     * 带超时的活跃窗口读取。
     *
     * @return 活跃窗口根节点
     * @author Joker.X
     */
    private suspend fun getTimeoutActiveWindow(): AccessibilityNodeInfo? {
        return suspendCancellableCoroutine { continuation ->
            val holder = atomic<Continuation<AccessibilityNodeInfo?>?>(continuation)
            scope.launch(Dispatchers.IO) {
                delay(500L.milliseconds)
                if (continuation.isActive) {
                    holder.getAndUpdate { null }?.resume(null)
                }
            }
            scope.launch(Dispatchers.IO) {
                val node = safeActiveWindow
                if (continuation.isActive) {
                    holder.getAndUpdate { null }?.resume(node)
                }
            }
        }
    }

    @Volatile
    private var querying = false

    /**
     * 启动一轮规则查询。
     *
     * @param byEvent 触发本次查询的事件
     * @param byForced 是否由强制匹配窗口触发
     * @param byDelayRule 仅重查指定规则
     * @author Joker.X
     */
    @Synchronized
    private fun startQueryJob(
        byEvent: A11yEvent? = null,
        byForced: Boolean = false,
        byDelayRule: ResolvedRule? = null,
    ) {
        if (!gate.matchingEnabled) return
        if (activityRuleFlow.value.currentRules.isEmpty()) return
        if (querying) return
        if (byEvent == null && service.justStarted && !hasOthersService) {
            return checkFutureStartJob()
        }
        scope.launch(queryDispatcher) {
            querying = true
            try {
                queryAction(byEvent, byForced, byDelayRule)
            } finally {
                checkFutureStartJob()
                querying = false
            }
        }
    }

    /**
     * 安排后续查询。
     *
     * 刚触发或刚切换应用时延迟重查，存在强制匹配规则时以强制模式重查。
     *
     * @author Joker.X
     */
    private fun checkFutureStartJob() {
        if (!gate.matchingEnabled) return
        val now = System.currentTimeMillis()
        if (now - lastTriggerTime < 3000L || now - appChangeTime < 3000L) {
            scope.launch(actionDispatcher) {
                delay(300.milliseconds)
                startQueryJob()
            }
        } else if (activityRuleFlow.value.hasFeatureAction) {
            scope.launch(actionDispatcher) {
                delay(300.milliseconds)
                startQueryJob(byForced = true)
            }
        }
    }

    /**
     * 修正顶层应用。
     *
     * @param rightAppId 正确的应用包名
     * @author Joker.X
     */
    private fun fixAppId(rightAppId: String) {
        if (!gate.matchingEnabled || currentTopActivity.appId == rightAppId) return
        A11yState.withTopActivityLock {
            val topCpn = RulePrivilegeHooks.topCpn()
            if (topCpn?.packageName == rightAppId) {
                A11yState.updateTopActivity(topCpn.packageName, topCpn.className)
            } else {
                A11yState.updateTopActivity(rightAppId, null)
            }
        }
        scope.launch(actionDispatcher) {
            delay(300.milliseconds)
            startQueryJob()
        }
    }

    /**
     * 执行一轮规则匹配与动作。
     *
     * @param byEvent 触发本次查询的事件
     * @param byForced 是否由强制匹配窗口触发
     * @param delayRule 仅处理指定规则
     * @author Joker.X
     */
    private suspend fun queryAction(
        byEvent: A11yEvent? = null,
        byForced: Boolean = false,
        delayRule: ResolvedRule? = null,
    ) {
        if (!gate.matchingEnabled) return
        val tempStateEvent = latestStateEvent
        val newEvents = if (delayRule != null) {
            // 延迟规则不消耗事件
            null
        } else {
            synchronized(queryEvents) {
                if (byEvent != null && queryEvents.isEmpty()) return
                (if (queryEvents.size > 1) {
                    val hasDiffItem = queryEvents.any { event ->
                        queryEvents.any { other -> !event.sameAs(other) }
                    }
                    if (hasDiffItem) {
                        // 事件节点不一致时全部丢弃，改用根节点查询
                        null
                    } else {
                        arrayOf(queryEvents[queryEvents.size - 2], queryEvents.last())
                    }
                } else if (queryEvents.size == 1) {
                    arrayOf(queryEvents.last())
                } else {
                    null
                }).apply { queryEvents.clear() }
            }
        }
        val activityRule = A11yState.currentRule
        activityRule.currentRules.forEach { rule ->
            if (rule.status == RuleStatus.Status3 && rule.matchDelayJob.value == null) {
                rule.matchDelayJob.value = scope.launch(actionDispatcher) {
                    delay(rule.matchDelay.milliseconds)
                    rule.matchDelayJob.value = null
                    startQueryJob(byDelayRule = rule)
                }
            }
        }
        if (activityRule.skipMatch) return
        var lastNode = if (newEvents == null || newEvents.size <= 1) {
            newEvents?.firstOrNull()?.safeSource
        } else {
            // 连续事件为同一节点时保留（常见于倒计时界面），否则丢弃改用根节点
            val lastEventNode = newEvents.last().safeSource
            if (lastEventNode == null || lastEventNode == newEvents[0].safeSource) lastEventNode else null
        }
        var lastNodeUsed = false
        if (!a11yContext.clearOldAppNodeCache()) {
            if (byEvent != null) {
                a11yContext.clearNodeCache(lastNode)
            }
        }
        // 事件不携带源节点时每轮只读取一次活跃窗口根节点，后续规则复用并刷新。
        if (lastNode == null) {
            lastNode = getTimeoutActiveWindow()
        }
        for (rule in activityRule.priorityRules) {
            if (!gate.matchingEnabled) return
            if (checkOutDate(activityRule, tempStateEvent)) break
            if (delayRule != null && delayRule !== rule) continue
            if (rule.status != RuleStatus.StatusOk) continue
            if (byForced && !rule.checkForced()) continue
            lastNode?.let { node ->
                val refreshOk = (!lastNodeUsed) || try {
                    val refreshed = node.refresh()
                    if (refreshed) node.setGeneratedTime()
                    refreshed
                } catch (_: Throwable) {
                    false
                }
                lastNodeUsed = true
                if (!refreshOk) lastNode = null
            }
            val nodeVal = (lastNode ?: getTimeoutActiveWindow()) ?: continue
            val rightAppId = nodeVal.packageName?.toString() ?: break
            val matchApp = rule.matchActivity(rightAppId)
            if (currentTopActivity.appId != rightAppId || (!matchApp && rule is AppRule)) {
                scope.launch(eventDispatcher) { fixAppId(rightAppId) }
                return
            }
            if (!matchApp) continue
            if (!gate.matchingEnabled) return
            val target = a11yContext.queryRule(rule, nodeVal) ?: continue
            if (rule.checkDelay() && rule.actionDelayJob.value == null) {
                rule.actionDelayJob.value = scope.launch(actionDispatcher) {
                    delay(rule.actionDelay.milliseconds)
                    rule.actionDelayJob.value = null
                    startQueryJob(byDelayRule = rule)
                }
                continue
            }
            if (rule.status != RuleStatus.StatusOk) break
            if (checkOutDate(activityRule, tempStateEvent)) break
            val actionStartMs = SystemClock.elapsedRealtime()
            val actionResult = gate.ifMatching { rule.performAction(target) } ?: return
            // 执行耗时随记录入库，供执行性能统计使用
            val actionCostMs = SystemClock.elapsedRealtime() - actionStartMs
            val topActivity = currentTopActivity
            if (actionResult.result) {
                rule.trigger()
                RuleSettingsState.incrementActionCount()
                scope.launch(actionDispatcher) {
                    delay(300.milliseconds)
                    startQueryJob()
                }
                if (actionResult.action != ActionPerformer.None.action &&
                    RuleSettingsState.storeFlow.value.actionToastEnabled
                ) {
                    RuleToast.showActionToast(rule)
                }
            }
            // 失败的动作同样入库：成功率统计依据完整的执行结果
            addActionLog(rule, topActivity, actionResult, actionCostMs)
        }
    }

    /**
     * 判断本轮查询是否已经过期。
     *
     * @param activityRule 本轮查询使用的规则快照
     * @param stateEvent 本轮查询开始时的窗口状态事件
     * @return 已过期时为 true
     * @author Joker.X
     */
    private fun checkOutDate(activityRule: ActivityRule, stateEvent: A11yEvent?): Boolean {
        if (stateEvent !== latestStateEvent) return true
        return activityRule !== A11yState.currentRule
    }
}
