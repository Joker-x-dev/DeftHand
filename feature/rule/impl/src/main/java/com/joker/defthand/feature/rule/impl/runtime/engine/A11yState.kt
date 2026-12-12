package com.joker.defthand.feature.rule.impl.runtime.engine

import android.content.ComponentName
import android.util.LruCache
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.feature.rule.api.model.RuleSummary
import com.joker.defthand.feature.rule.api.model.ResetMatchType
import com.joker.defthand.feature.rule.api.model.ResolvedRule
import com.joker.defthand.feature.rule.api.model.RuleStatus
import com.joker.defthand.core.foundation.scope.appScope
import com.joker.defthand.feature.rule.api.state.RuleSettingsState
import com.joker.defthand.feature.rule.api.state.RuleSubscriptionState
import com.joker.defthand.core.foundation.util.log.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.joker.defthand.feature.rule.api.model.appChangeTime
import com.joker.defthand.feature.rule.api.repository.RuleActionLogEntry
import com.joker.defthand.feature.rule.api.repository.RuleActivityLogEntry
import com.joker.defthand.feature.rule.api.repository.RuleLogRecorderRegistry
import com.joker.defthand.feature.rule.api.state.TopActivityProvider
import kotlinx.coroutines.flow.onEach
import com.joker.defthand.feature.rule.api.model.TopActivity
import kotlinx.coroutines.flow.launchIn



/**
 * 当前应用可见的规则集合。
 *
 * 由顶层活动与规则汇总派生，是引擎每轮匹配的输入。规则汇总引用未变化时复用上一次结果，
 * 避免重复过滤上千条规则。
 *
 * @param topActivity 当前顶层活动
 * @param ruleSummary 当前生效的规则汇总
 * @author Joker.X
 */
class ActivityRule(
    val topActivity: TopActivity = TopActivity(),
    val ruleSummary: RuleSummary = RuleSummary(),
) {
    private val blockMatch = RuleSettingsState.checkAppBlockMatch(topActivity.appId)

    // 按页面禁用时当前页面不执行任何规则，与按应用禁用走同一拦截路径
    private val pageDisabled =
        RuleSettingsState.checkPageDisabled(topActivity.appId, topActivity.activityId)

    private val rulesBlocked = blockMatch || pageDisabled

    /** 当前应用的规则。 */
    val appRules = ruleSummary.appIdToRules[topActivity.appId] ?: emptyList()

    private val activityRules = if (rulesBlocked) {
        emptyList()
    } else {
        appRules.filter { it.matchActivity(topActivity.appId, topActivity.activityId) }
    }

    /** 当前生效的全局规则。 */
    val globalRules = if (rulesBlocked) {
        emptyList()
    } else {
        ruleSummary.globalRules.filter { it.matchActivity(topActivity.appId, topActivity.activityId) }
    }

    /** 当前生效的全部规则，按执行顺序排列。 */
    val currentRules = (activityRules + globalRules).sortedBy { it.order }

    private val hasPriorityRule = currentRules.size > 1 && currentRules.any { it.priorityEnabled }

    /** 当前是否处于优先级窗口内。 */
    val activePriority: Boolean
        get() = hasPriorityRule && currentRules.any { it.isPriority() }

    /** 按优先级重排后的规则列表。 */
    val priorityRules: List<ResolvedRule>
        get() = if (hasPriorityRule) {
            currentRules.sortedBy { if (it.isPriority()) 0 else 1 }
        } else {
            currentRules
        }

    /** 当前是否无需匹配，全部规则都不可执行时跳过节点读取。 */
    val skipMatch: Boolean
        get() = currentRules.all { !it.status.ok }

    /** 当前是否可以停止消费事件，全部规则都不会再恢复时停止入队。 */
    val skipConsumeEvent: Boolean
        get() = currentRules.all { !it.status.alive }

    /** 是否存在处于强制匹配窗口且可执行的规则。 */
    val hasFeatureAction: Boolean
        get() = currentRules.any { rule ->
            rule.checkForced() && (rule.status == RuleStatus.StatusOk || rule.status == RuleStatus.Status5)
        }
}

/**
 * 顶层活动来源。
 *
 * @author Joker.X
 */
sealed class ActivityScene {
    /** 亮屏唤醒。 */
    data object ScreenOn : ActivityScene()

    /** 无障碍事件推断。 */
    data object A11y : ActivityScene()

    /** 特权服务的任务栈回调。 */
    data object TaskStack : ActivityScene()
}

/**
 * 顶层活动状态。
 *
 * 顶层活动的判定同时来自无障碍事件与特权服务的任务栈回调，两者时序不一致，
 * 因此所有写入都必须在同一把锁内完成，并按来源做时间窗去抖。
 *
 * @author Joker.X
 */
object A11yState {
    private val lock = Any()

    /**
     * 在顶层活动锁内执行操作。
     *
     * 解析顶层活动可能阻塞在特权服务，因此查询、判断与更新必须在同一临界区内完成。
     *
     * @param block 临界区操作
     * @return 操作结果
     * @author Joker.X
     */
    fun <T> withTopActivityLock(block: () -> T): T = synchronized(lock, block)

    /** 当前顶层活动与规则集合。 */
    val activityRuleFlow: StateFlow<ActivityRule>
        field = MutableStateFlow(ActivityRule())

    /** 当前顶层活动与规则集合的快照。 */
    val currentRule: ActivityRule
        get() = synchronized(lock) { activityRuleFlow.value }

    /**
     * 亮屏后强制刷新顶层活动。
     *
     * @author Joker.X
     */
    fun onScreenForcedActive(): Unit = synchronized(lock) {
        val top = activityRuleFlow.value.topActivity
        updateTopActivity(top.appId, top.activityId, ActivityScene.ScreenOn)
    }

    private var lastValidActivity: TopActivity = activityRuleFlow.value.topActivity
        set(value) {
            if (value.activityId != null) field = value
        }

    private var lastActivityUpdateTime = 0L
    private var lastActivityForceUpdateTime = 0L
    private val tempActivityLogList = mutableListOf<RuleActivityLogEntry>()
    private var lastAppId = ""

    /**
     * 更新顶层活动。
     *
     * 无障碍事件与任务栈回调的时序不同，需要按来源做时间窗去抖，避免同一界面被反复重置匹配状态。
     *
     * @param appId 应用包名
     * @param activityId 界面名
     * @param scene 来源
     * @author Joker.X
     */
    fun updateTopActivity(
        appId: String,
        activityId: String?,
        scene: ActivityScene = ActivityScene.A11y,
    ): Unit = synchronized(lock) {
        val now = System.currentTimeMillis()
        if (scene == ActivityScene.TaskStack) {
            updateTopTaskAppId(appId)
        }
        val oldActivity = activityRuleFlow.value.topActivity
        val oldActivityRule = activityRuleFlow.value
        val idChanged = scene == ActivityScene.ScreenOn || appId != oldActivityRule.topActivity.appId
        val isSame = scene != ActivityScene.ScreenOn && oldActivity.sameAs(appId, activityId)
        if (scene == ActivityScene.TaskStack) {
            lastActivityForceUpdateTime = now
        } else if (scene == ActivityScene.A11y) {
            if (idChanged && lastActivityForceUpdateTime > 0) {
                // 任务栈回调多数场景快于无障碍事件，忽略随后到达的重复事件
                if (now - lastActivityForceUpdateTime < 1000) return@synchronized
                if (activityId != null && now - lastActivityForceUpdateTime < 3000) return@synchronized
            }
            if (isSame && now - lastActivityUpdateTime < 1000) return@synchronized
        }
        val number = if (isSame) oldActivity.number + 1 else 0
        val topActivity = TopActivity(
            appId = appId,
            activityId = activityId ?: lastValidActivity.takeIf { it.appId == appId }?.activityId,
            number = number,
        )
        lastValidActivity = oldActivity
        lastActivityUpdateTime = now
        tempActivityLogList.add(RuleActivityLogEntry(appId = appId, activityId = activityId, ctime = now))
        // 攒够一批或切回本应用时落库：打开日志页面本身会切回本应用，此时先落库才能立刻看到记录
        val flushImmediately =
            appId == AppRuntimeContext.application.packageName
        // 关闭界面切换日志时丢弃待落库记录，避免设置关闭后仍写入历史批次
        if (!RuleSettingsState.storeFlow.value.enableActivityLog) {
            tempActivityLogList.clear()
        } else if (tempActivityLogList.size >= ACTIVITY_LOG_BATCH_SIZE || flushImmediately) {
            val logs = tempActivityLogList.toList()
            tempActivityLogList.clear()
            appScope.launch(Dispatchers.IO) {
                runCatching { RuleLogRecorderRegistry.recorder?.recordActivity(logs) }
            }
            // 事件日志同样立即落库，保证打开日志页面即可看到记录
            A11yEventLogBuffer.flush()
        }
        val ruleSummary = RuleSubscriptionState.ruleSummaryFlow.value
        val topChanged = idChanged || oldActivityRule.topActivity != topActivity
        val ruleChanged = oldActivityRule.ruleSummary !== ruleSummary
        if (topChanged || ruleChanged) {
            val newActivityRule = ActivityRule(ruleSummary = ruleSummary, topActivity = topActivity)
            if (idChanged) {
                val oldAppId = lastAppId
                lastAppId = appId
                appChangeTime = now
                ruleSummary.globalRules.forEach { it.resetState(now) }
                ruleSummary.appIdToRules[oldActivityRule.topActivity.appId]?.forEach {
                    it.resetState(now)
                }
                newActivityRule.appRules.forEach { it.resetState(now) }
            } else {
                newActivityRule.currentRules.forEach { rule ->
                    when (rule.resetMatchType) {
                        ResetMatchType.App -> if (rule.isFirstMatchApp) rule.resetState(now)
                        ResetMatchType.Activity -> rule.resetState(now)
                        ResetMatchType.Match -> {
                            if (!oldActivityRule.currentRules.contains(rule)) rule.resetState(now)
                        }
                    }
                }
            }
            activityRuleFlow.value = newActivityRule
            AppLogger.d("${oldActivity.format()} -> ${topActivity.format()} (scene=$scene)")
        }
    }
}

/** 界面记录批量写入条数。 */
private const val ACTIVITY_LOG_BATCH_SIZE = 20

/** 顶层活动 Flow。 */
val activityRuleFlow: StateFlow<ActivityRule>
    get() = A11yState.activityRuleFlow

/** 顶层活动 Flow，仅界面切换时发出。 */
val topActivityFlow = activityRuleFlow.map { it.topActivity }.distinctUntilChanged()

/** 当前顶层活动快照。 */
val currentTopActivity: TopActivity
    get() = activityRuleFlow.value.topActivity

/** 顶层活动同步到宿主，供数据层在不依赖引擎的情况下读取。 */
private val topActivitySync = activityRuleFlow
    .onEach { TopActivityProvider.current = it.topActivity }
    .launchIn(appScope)

/** 任务栈回调上报的顶层应用包名。 */
val topAppIdFlow: StateFlow<String>
    get() = TopTaskAppIdState.flow

/**
 * 任务栈回调上报的顶层应用状态。
 *
 * @author Joker.X
 */
private object TopTaskAppIdState {
    /** 顶层应用包名。 */
    val flow: MutableStateFlow<String> = MutableStateFlow("")
}

/**
 * 由任务栈回调更新顶层应用。
 *
 * @param appId 应用包名
 * @author Joker.X
 */
fun updateTopTaskAppId(appId: String) {
    TopTaskAppIdState.flow.value = appId
}

private object ActivityCache : LruCache<Pair<String, String>, Boolean>(256) {
    override fun create(key: Pair<String, String>): Boolean = try {
        AppRuntimeContext.application.packageManager.getActivityInfo(
            ComponentName(key.first, key.second),
            0,
        )
        true
    } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
        false
    }
}

/**
 * 判断组件是否为当前应用的真实界面。
 *
 * 部分应用会发送虚假界面事件，需要通过包管理器校验组件是否存在。
 *
 * @param appId 应用包名
 * @param activityId 界面名
 * @return 为真实界面时返回 true
 * @author Joker.X
 */
fun isActivity(appId: String, activityId: String): Boolean =
    currentTopActivity.sameAs(appId, activityId) || ActivityCache.get(appId to activityId)

/**
 * 记录一次规则触发。
 *
 * 成功与失败的动作都写入，成功率统计需要完整的执行结果。
 *
 * @param rule 触发的规则
 * @param topActivity 触发时的顶层活动
 * @param result 动作执行结果
 * @param costMs 动作执行耗时，毫秒
 * @author Joker.X
 */
fun addActionLog(
    rule: ResolvedRule,
    topActivity: TopActivity,
    result: com.joker.defthand.feature.rule.api.model.ActionResult,
    costMs: Long,
) {
    val entry = RuleActionLogEntry(
        appId = topActivity.appId,
        activityId = topActivity.activityId,
        subsId = rule.subsItem.id,
        subsVersion = rule.rawSubs.version,
        groupKey = rule.g.group.key,
        groupType = rule.g.group.groupType,
        ruleIndex = rule.index,
        ruleKey = rule.key,
        costMs = costMs,
        ctime = System.currentTimeMillis(),
    )
    appScope.launch(Dispatchers.IO) {
        runCatching {
            RuleLogRecorderRegistry.recorder?.recordAction(entry, result)
        }.onFailure { AppLogger.d("写入触发记录失败", it) }
    }
}
