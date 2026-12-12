package com.joker.defthand.feature.rule.api.model

import android.view.accessibility.AccessibilityNodeInfo
import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.rule.api.model.appChangeTime
import com.joker.defthand.feature.rule.api.model.lastTriggerRule
import com.joker.defthand.feature.rule.api.model.lastTriggerTime
import com.joker.defthand.feature.rule.api.selector.MatchOptions
import com.joker.defthand.feature.rule.api.selector.Selector
import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.update
import kotlinx.coroutines.Job

/**
 * 已解析的规则。
 *
 * 解析阶段把规则级字段与规则组级字段合并为最终生效值，并预编译选择器；
 * 运行阶段维护执行次数、冷却与触发延迟等状态。
 *
 * @param rule 规则定义
 * @param g 所属规则组
 * @author Joker.X
 */
sealed class ResolvedRule(
    val rule: RawSubscription.RawRuleProps,
    val g: ResolvedGroup,
) {
    private val group = g.group

    /** 所属订阅索引。 */
    val subsItem = g.subsItem

    /** 所属订阅。 */
    val rawSubs = g.subscription

    /** 规则键。 */
    val key = rule.key

    /** 规则在规则组内的下标，用于触发记录定位。 */
    val index = group.rules.indexOfFirst { it === rule }

    /** 规则组的排除配置。 */
    val excludeData = g.excludeData

    private val preKeys = (rule.preKeys ?: emptyList()).toSet()

    /** 必须全部命中的选择器。 */
    val matches = (rule.matches ?: emptyList()).map { group.cacheMap[it] ?: Selector.compile(it).value }

    /** 至少命中一个的选择器。 */
    val anyMatches =
        (rule.anyMatches ?: emptyList()).map { group.cacheMap[it] ?: Selector.compile(it).value }

    /** 必须不命中的选择器。 */
    val excludeMatches =
        (rule.excludeMatches ?: emptyList()).map { group.cacheMap[it] ?: Selector.compile(it).value }

    /** 全部不可命中的选择器。 */
    val excludeAllMatches =
        (rule.excludeAllMatches ?: emptyList()).map { group.cacheMap[it] ?: Selector.compile(it).value }

    private val resetMatch = rule.resetMatch ?: group.resetMatch

    /** 匹配延迟，单位毫秒。 */
    val matchDelay = rule.matchDelay ?: group.matchDelay ?: 0L

    /** 执行延迟，单位毫秒。 */
    val actionDelay = rule.actionDelay ?: group.actionDelay ?: 0L

    private val matchTime = rule.matchTime ?: group.matchTime
    private val forcedTime = rule.forcedTime ?: group.forcedTime ?: 0L

    /** 选择器匹配选项。 */
    val matchOptions = MatchOptions(fastQuery = rule.fastQuery ?: group.fastQuery ?: false)

    /** 是否从根节点开始匹配。 */
    val matchRoot = rule.matchRoot ?: group.matchRoot ?: false

    /** 执行顺序。 */
    val order = rule.order ?: group.order ?: 0

    private val actionCdKey = rule.actionCdKey ?: group.actionCdKey

    /** 执行冷却，单位毫秒。 */
    private val actionCd = rule.actionCd ?: if (actionCdKey != null) {
        group.rules.find { it.key == actionCdKey }?.actionCd
    } else {
        null
    } ?: group.actionCd ?: 1000L

    private val actionMaximumKey = rule.actionMaximumKey ?: group.actionMaximumKey

    /** 最大执行次数，null 表示不限制。 */
    private val actionMaximum = rule.actionMaximum ?: if (actionMaximumKey != null) {
        group.rules.find { it.key == actionMaximumKey }?.actionMaximum
    } else {
        null
    } ?: group.actionMaximum

    private val hasSlowSelector by lazy {
        (matches + excludeMatches + anyMatches + excludeAllMatches).any { it.isSlow(matchOptions) }
    }

    /** 优先级时长，单位毫秒。 */
    val priorityTime = rule.priorityTime ?: group.priorityTime ?: 0

    /** 优先级内最大执行次数。 */
    val priorityActionMaximum = rule.priorityActionMaximum ?: group.priorityActionMaximum ?: 1

    /** 是否启用优先级。 */
    val priorityEnabled: Boolean
        get() = priorityTime > 0

    /**
     * 判断规则当前是否处于优先级窗口内。
     *
     * @return 处于优先级窗口内时为 true
     * @author Joker.X
     */
    fun isPriority(): Boolean {
        if (!priorityEnabled) return false
        if (priorityActionMaximum <= actionCount.value) return false
        if (!status.ok) return false
        val now = System.currentTimeMillis()
        return now - matchChangedTime.value < priorityTime + matchDelay
    }

    /** 是否为慢速规则，慢速规则在自动维护时提示用户。 */
    val isSlow by lazy {
        preKeys.isEmpty() && (matchTime == null || matchTime > 10_000L) && hasSlowSelector
    }

    /**
     * 绑定同组规则，用于共享计数、共享冷却与前置规则。
     *
     * @param groupToRules 规则组定义到规则列表的映射
     * @author Joker.X
     */
    fun bindGroupRules(groupToRules: Map<out RawSubscription.RawGroupProps, List<ResolvedRule>>) {
        val selfGroupRules = groupToRules[group] ?: emptyList()
        val othersGroupRules =
            (group.scopeKeys ?: emptyList()).distinct().filter { it != group.key }
                .flatMap { key ->
                    groupToRules.entries.find { it.key.key == key }?.value ?: emptyList()
                }
        val groupRules = selfGroupRules + othersGroupRules
        if (actionMaximumKey != null) {
            groupRules.find { it.key == actionMaximumKey }?.let { otherRule ->
                actionCount = otherRule.actionCount
            }
        }
        if (actionCdKey != null) {
            groupRules.find { it.key == actionCdKey }?.let { otherRule ->
                actionTriggerTime = otherRule.actionTriggerTime
            }
        }
        preRules = groupRules.filter { otherRule ->
            otherRule.key != null && preKeys.contains(otherRule.key)
        }.toSet()
    }

    private var preRules = emptySet<ResolvedRule>()

    private var actionDelayTriggerTime = atomic(0L)

    /** 执行延迟任务。 */
    val actionDelayJob = atomic<Job?>(null)

    /**
     * 判断是否需要进入执行延迟。
     *
     * @return 首次调用返回 true
     * @author Joker.X
     */
    fun checkDelay(): Boolean {
        if (actionDelay > 0 && actionDelayTriggerTime.value == 0L) {
            actionDelayTriggerTime.value = System.currentTimeMillis()
            return true
        }
        return false
    }

    /**
     * 判断是否处于强制匹配窗口。
     *
     * @return 处于强制匹配窗口时为 true
     * @author Joker.X
     */
    fun checkForced(): Boolean {
        if (forcedTime <= 0) return false
        return System.currentTimeMillis() < matchChangedTime.value + matchDelay + forcedTime
    }

    private var actionTriggerTime = atomic(0L)

    /**
     * 记录一次触发。
     *
     * @author Joker.X
     */
    fun trigger() {
        val now = System.currentTimeMillis()
        actionTriggerTime.value = now
        actionDelayTriggerTime.value = 0L
        actionCount.incrementAndGet()
        lastTriggerTime = now
        lastTriggerRule = this
    }

    private var actionCount = atomic(0)

    /** 本条规则的累计触发次数。 */
    val triggerCount: Int
        get() = actionCount.value

    private val matchChangedTime = atomic(0L)

    /** 本条规则是否在本次应用进入后还未匹配过。 */
    val isFirstMatchApp: Boolean
        get() = matchChangedTime.value < appChangeTime

    private val matchLimitTime = (matchTime ?: 0) + matchDelay

    /** 匹配状态重置时机。 */
    val resetMatchType = ResetMatchType.allSubObject.find { it.value == resetMatch }
        ?: ResetMatchType.Activity

    /**
     * 重置规则运行状态。
     *
     * @param time 重置时刻
     * @author Joker.X
     */
    fun resetState(time: Long) {
        actionCount.value = 0
        actionDelayTriggerTime.value = 0L
        actionTriggerTime.value = 0
        actionDelayJob.update {
            it?.cancel()
            null
        }
        matchDelayJob.update {
            it?.cancel()
            null
        }
        matchChangedTime.value = time
    }

    private val performer = ActionPerformer.getAction(
        rule.action ?: rule.position?.let { ActionPerformer.ClickCenter.action }
        ?: rule.swipeArg?.let { ActionPerformer.Swipe.action }
    )

    /**
     * 在目标节点上执行本条规则的动作。
     *
     * @param node 目标节点
     * @return 动作执行结果
     * @author Joker.X
     */
    suspend fun performAction(node: AccessibilityNodeInfo) = performer.perform(node, rule)

    /** 匹配延迟任务。 */
    val matchDelayJob = atomic<Job?>(null)

    /** 当前规则状态。 */
    val status: RuleStatus
        get() {
            if (actionMaximum != null && actionCount.value >= actionMaximum) {
                return RuleStatus.Status1
            }
            if (preRules.isNotEmpty() && !preRules.any { it === lastTriggerRule }) {
                return RuleStatus.Status2
            }
            val now = System.currentTimeMillis()
            val changed = matchChangedTime.value
            if (matchDelay > 0 && now - changed < matchDelay) {
                return RuleStatus.Status3
            }
            if (matchTime != null && now - changed > matchLimitTime) {
                return RuleStatus.Status4
            }
            if (actionTriggerTime.value + actionCd > now) {
                return RuleStatus.Status5
            }
            val delayStart = actionDelayTriggerTime.value
            if (delayStart > 0 && delayStart + actionDelay > now) {
                return RuleStatus.Status6
            }
            return RuleStatus.StatusOk
        }

    /**
     * 生成规则状态描述，用于日志与触发记录。
     *
     * @return 规则状态描述
     * @author Joker.X
     */
    fun statusText(): String {
        return "id:${subsItem.id}, v:${rawSubs.version}, type:$type, " +
            "gKey=${group.key}, gName:${group.name}, index:$index, key:$key, status:${status.name}"
    }

    /** 规则类型，应用规则或全局规则。 */
    abstract val type: String

    /**
     * 判断规则是否作用于当前应用与界面。
     *
     * @param appId 当前应用包名
     * @param activityId 当前界面名
     * @return 生效时为 true
     * @author Joker.X
     */
    abstract fun matchActivity(appId: String, activityId: String? = null): Boolean
}

/**
 * 匹配状态重置时机。
 *
 * @param value 持久化取值
 * @author Joker.X
 */
sealed class ResetMatchType(val value: String) {
    /** 切换界面时重置。 */
    data object Activity : ResetMatchType("activity")

    /** 每次匹配后重置。 */
    data object Match : ResetMatchType("match")

    /** 切换应用时重置。 */
    data object App : ResetMatchType("app")

    companion object {
        /** 全部重置时机。 */
        val allSubObject by lazy { listOf(Activity, Match, App) }
    }
}

/**
 * 规则运行状态。
 *
 * @param name 状态名称
 * @author Joker.X
 */
sealed class RuleStatus(val name: String) {
    /** 可执行。 */
    data object StatusOk : RuleStatus("ok")

    /** 达到最大执行次数。 */
    data object Status1 : RuleStatus("达到最大执行次数")

    /** 需要提前触发某个规则。 */
    data object Status2 : RuleStatus("需要提前触发某个规则")

    /** 处于匹配延迟。 */
    data object Status3 : RuleStatus("处于匹配延迟")

    /** 超出匹配时间。 */
    data object Status4 : RuleStatus("超出匹配时间")

    /** 处于冷却时间。 */
    data object Status5 : RuleStatus("处于冷却时间")

    /** 处于触发延迟。 */
    data object Status6 : RuleStatus("处于触发延迟")

    /** 是否可执行。 */
    val ok: Boolean
        get() = this === StatusOk

    /** 是否仍可能恢复执行。 */
    val alive: Boolean
        get() = this !== Status1 && this !== Status2 && this !== Status4
}

/**
 * 补全相对界面名。
 *
 * 以 `.` 开头的界面名需要拼接应用包名，规则与 Android 清单中的写法一致。
 *
 * @param appId 应用包名
 * @param activityIds 界面名列表
 * @return 补全后的界面名列表
 * @author Joker.X
 */
fun getFixActivityIds(appId: String, activityIds: List<String>?): List<String> {
    if (activityIds.isNullOrEmpty()) return emptyList()
    return activityIds.map { activityId ->
        if (activityId.startsWith('.')) appId + activityId else activityId
    }
}
