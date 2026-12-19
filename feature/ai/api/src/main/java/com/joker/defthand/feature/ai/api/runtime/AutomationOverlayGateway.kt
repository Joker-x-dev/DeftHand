package com.joker.defthand.feature.ai.api.runtime

import com.joker.defthand.feature.ai.api.model.AiRunSnapshot
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * 共享覆盖层所有者。
 *
 * 普通 AI 任务与语音操控会话共用同一套灵动岛、四边炫光与动作反馈宿主，
 * 通过所有者区分展示内容与控制目标。
 *
 * @author Joker.X
 */
enum class AutomationOwner {

    /** 普通 AI 任务。 */
    AI,

    /** 语音操控会话。 */
    VOICE_CONTROL,
}

/**
 * 覆盖层任务结束光效语气。
 *
 * @author Joker.X
 */
enum class AutomationCompletionTone {

    /** 任务成功：绿色完成光效。 */
    SUCCESS,

    /** 任务失败或被取消：红色光效。 */
    FAILURE,
}

/**
 * 一次任务结束光效。
 *
 * 携带自增标识，覆盖层按标识判断是否已播放，避免同一结果被重复播放。
 *
 * @param tone 结束语气
 * @param id 光效标识，每次任务结束自增
 * @author Joker.X
 */
data class AutomationCompletion(
    val tone: AutomationCompletionTone,
    val id: Long,
)

/**
 * 覆盖层控制回调。
 *
 * 灵动岛上的暂停、继续、结束与确认操作按当前活跃所有者转发到对应运行时。
 *
 * @author Joker.X
 */
interface AutomationOverlayControls {

    /** 请求结束当前任务。 */
    fun requestStop()

    /** 请求暂停当前任务。 */
    fun requestPause()

    /** 请求继续当前任务。 */
    fun requestResume()

    /** 允许执行待确认的敏感动作。 */
    fun requestApproveConfirm()

    /** 拒绝执行待确认的敏感动作。 */
    fun requestRejectConfirm()
}

/**
 * 共享覆盖层网关。
 *
 * 聚合普通 AI 与语音操控的运行快照、执行状态与结束光效，向灵动岛、四边炫光、小窗与悬浮球
 * 提供统一状态流；覆盖层的控制操作按当前活跃所有者路由，避免两套宿主并存。
 *
 * 语音会话运行、待确认或执行动作时接管展示；其余情况使用普通 AI 的运行快照，
 * 未启用语音时保持普通 AI 原有行为。
 *
 * @author Joker.X
 */
object AutomationOverlayGateway {

    /** 网关内部协程作用域，进程级常驻。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 各所有者运行快照。 */
    private val snapshots = ConcurrentHashMap<AutomationOwner, MutableStateFlow<AiRunSnapshot>>()

    /** 各所有者执行状态。 */
    private val taskActiveByOwner = ConcurrentHashMap<AutomationOwner, MutableStateFlow<Boolean>>()

    /** 各所有者控制回调。 */
    private val controls = ConcurrentHashMap<AutomationOwner, AutomationOverlayControls>()

    /** 当前活跃所有者。 */
    private val _owner = MutableStateFlow(AutomationOwner.AI)

    /** 对外暴露的当前活跃所有者。 */
    val owner: StateFlow<AutomationOwner> = _owner.asStateFlow()

    /** 统一运行快照，覆盖层直接订阅。 */
    private val _state = MutableStateFlow(AiRunSnapshot())
    val state: StateFlow<AiRunSnapshot> = _state.asStateFlow()

    /** 统一执行状态，覆盖层据此展示闪烁光效。 */
    private val _taskActive = MutableStateFlow(false)
    val taskActive: StateFlow<Boolean> = _taskActive.asStateFlow()

    /** 最近一次任务结束光效。 */
    private val _completion = MutableStateFlow<AutomationCompletion?>(null)
    val completion: StateFlow<AutomationCompletion?> = _completion.asStateFlow()

    /** 结束光效标识序列。 */
    private val completionSequence = AtomicLong(0L)

    init {
        // 初始化各所有者的空状态，避免订阅时缺少条目。
        AutomationOwner.entries.forEach { owner ->
            snapshots[owner] = MutableStateFlow(AiRunSnapshot())
            taskActiveByOwner[owner] = MutableStateFlow(false)
        }
        // 根据活跃所有者选择对外快照。
        scope.launch {
            combine(_owner, snapshotFlow(AutomationOwner.AI), snapshotFlow(AutomationOwner.VOICE_CONTROL)) {
                    owner, ai, voice ->
                if (owner == AutomationOwner.VOICE_CONTROL) voice else ai
            }.collect { snapshot -> _state.value = snapshot }
        }
        // 根据活跃所有者选择对外执行状态。
        scope.launch {
            combine(
                _owner,
                taskActiveFlow(AutomationOwner.AI),
                taskActiveFlow(AutomationOwner.VOICE_CONTROL),
            ) { owner, ai, voice ->
                if (owner == AutomationOwner.VOICE_CONTROL) voice else ai
            }.collect { active -> _taskActive.value = active }
        }
    }

    /**
     * 发布指定所有者的运行快照。
     *
     * @param owner 所有者
     * @param snapshot 运行快照
     */
    fun publish(owner: AutomationOwner, snapshot: AiRunSnapshot) {
        snapshots.getValue(owner).value = snapshot
        refreshOwner()
    }

    /**
     * 发布指定所有者的执行状态。
     *
     * @param owner 所有者
     * @param active 是否正在执行动作
     */
    fun publishTaskActive(owner: AutomationOwner, active: Boolean) {
        taskActiveByOwner.getValue(owner).value = active
        refreshOwner()
    }

    /**
     * 注册指定所有者的控制回调。
     *
     * @param owner 所有者
     * @param callback 控制回调
     */
    fun registerControls(owner: AutomationOwner, callback: AutomationOverlayControls) {
        controls[owner] = callback
    }

    /**
     * 清除指定所有者的控制回调。
     *
     * @param owner 所有者
     */
    fun unregisterControls(owner: AutomationOwner) {
        controls.remove(owner)
    }

    /**
     * 清除指定所有者的快照与执行状态，用于会话结束后的复位。
     *
     * @param owner 所有者
     */
    fun clear(owner: AutomationOwner) {
        snapshots.getValue(owner).value = AiRunSnapshot()
        taskActiveByOwner.getValue(owner).value = false
        refreshOwner()
    }

    /**
     * 发布一次任务结束光效。
     *
     * @param success 是否成功
     */
    fun complete(success: Boolean) {
        _completion.value = AutomationCompletion(
            tone = if (success) AutomationCompletionTone.SUCCESS else AutomationCompletionTone.FAILURE,
            id = completionSequence.incrementAndGet(),
        )
    }

    /** 清除最近一次结束光效，新一轮任务开始时调用。 */
    fun clearCompletion() {
        _completion.value = null
    }

    /** 请求结束当前活跃所有者的任务。 */
    fun requestStop() {
        controls[_owner.value]?.requestStop()
    }

    /** 请求暂停当前活跃所有者的任务。 */
    fun requestPause() {
        controls[_owner.value]?.requestPause()
    }

    /** 请求继续当前活跃所有者的任务。 */
    fun requestResume() {
        controls[_owner.value]?.requestResume()
    }

    /** 允许执行当前活跃所有者待确认的敏感动作。 */
    fun requestApproveConfirm() {
        controls[_owner.value]?.requestApproveConfirm()
    }

    /** 拒绝执行当前活跃所有者待确认的敏感动作。 */
    fun requestRejectConfirm() {
        controls[_owner.value]?.requestRejectConfirm()
    }

    /** 对外暴露指定所有者的快照流。 */
    private fun snapshotFlow(owner: AutomationOwner): StateFlow<AiRunSnapshot> =
        snapshots.getValue(owner).asStateFlow()

    /** 对外暴露指定所有者的执行状态流。 */
    private fun taskActiveFlow(owner: AutomationOwner): StateFlow<Boolean> =
        taskActiveByOwner.getValue(owner).asStateFlow()

    /** 根据各所有者活跃状态刷新当前所有者。 */
    private fun refreshOwner() {
        val voice = snapshots.getValue(AutomationOwner.VOICE_CONTROL).value
        val voiceActive = voice.running || voice.pendingConfirm != null ||
            taskActiveByOwner.getValue(AutomationOwner.VOICE_CONTROL).value
        _owner.value = if (voiceActive) AutomationOwner.VOICE_CONTROL else AutomationOwner.AI
    }
}
