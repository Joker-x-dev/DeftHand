package com.joker.defthand.feature.ai.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import com.joker.defthand.core.foundation.context.AppRuntimeContext
import com.joker.defthand.core.state.AppSnackbar
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTask
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskScheduleCalculator
import com.joker.defthand.feature.ai.api.model.scheduled.ScheduledTaskTriggerKind
import com.joker.defthand.feature.ai.api.repository.ScheduledTaskRepository
import com.joker.defthand.feature.ai.impl.R as AiImplRes
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskManualTriggerResult
import com.joker.defthand.feature.ai.impl.runtime.scheduler.ScheduledTaskRunner
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealth
import com.joker.defthand.feature.ai.impl.state.ScheduledTaskHealthSnapshot
import com.joker.defthand.feature.ai.impl.state.ScheduledTasksUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * 定时任务列表页 ViewModel。
 *
 * 读取任务集合并观察进行中的运行；展示后台执行环境快照，启用开关、立即试跑与停止动作均经运行编排落库。
 * 排期摘要由排期计算器按任务时区生成，页面不自行拼接排期文案。
 */
@HiltViewModel
internal class ScheduledTasksViewModel @Inject constructor(
    private val repository: ScheduledTaskRepository,
    private val runner: ScheduledTaskRunner,
) : BaseViewModel() {

    /** 页面阶段可变状态源。 */
    private val _uiState = MutableStateFlow<ScheduledTasksUiState>(ScheduledTasksUiState.Loading)

    /** 对外暴露的页面阶段。 */
    val uiState: StateFlow<ScheduledTasksUiState> = _uiState.asStateFlow()

    /** 任务集合可变状态源。 */
    private val _tasks = MutableStateFlow<List<ScheduledTask>>(emptyList())

    /** 对外暴露的任务集合，排序为启用优先、最近触发优先。 */
    val tasks: StateFlow<List<ScheduledTask>> = _tasks.asStateFlow()

    /** 进行中的任务标识。 */
    val activeTaskIds: StateFlow<Set<String>> = runner.activeTaskIds

    /** 当前后台执行环境快照。 */
    private val _health = MutableStateFlow(ScheduledTaskHealthSnapshot())

    /** 对外暴露的后台环境快照。 */
    val health: StateFlow<ScheduledTaskHealthSnapshot> = _health.asStateFlow()

    /** 当前任务集合观察作业，重试时先取消旧作业。 */
    private var observeJob: Job? = null

    init {
        observeTasks()
        refreshHealth()
    }

    /** 重新开始观察任务集合；失败态点击重试时回到加载阶段并重新订阅。 */
    fun retryLoad() {
        _uiState.value = ScheduledTasksUiState.Loading
        observeTasks()
        refreshHealth()
    }

    private fun observeTasks() {
        observeJob?.cancel()
        observeJob = viewModelScope.launch {
            repository.observeTasks()
                .catch { _uiState.value = ScheduledTasksUiState.Error }
                .collect { list ->
                    _tasks.value = list
                    _uiState.value = ScheduledTasksUiState.Success
                }
        }
    }

    /** 重新读取后台执行环境快照，页面恢复前台时调用。 */
    fun refreshHealth() {
        runCatching { ScheduledTaskHealth.snapshot(AppRuntimeContext.application) }
            .onSuccess { _health.value = it }
    }

    /** 切换任务启用状态，失败时给出提示。 */
    fun setEnabled(taskId: String, enabled: Boolean) {
        viewModelScope.launch {
            val updated = runCatching { repository.setEnabled(taskId, enabled) }.getOrNull()
            if (updated == null) {
                AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_operation_failed)
            } else if (enabled && updated.schedule.kind == ScheduledTaskTriggerKind.ONCE && !updated.enabled) {
                AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_once_expired)
            }
        }
    }

    /** 立即试跑任务；已有运行或任务不存在时给出提示。 */
    fun runNow(taskId: String) {
        viewModelScope.launch {
            when (runner.requestRunNow(taskId)) {
                ScheduledTaskManualTriggerResult.Started -> Unit
                ScheduledTaskManualTriggerResult.AlreadyRunning ->
                    AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_already_running)
                ScheduledTaskManualTriggerResult.NotFound ->
                    AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_task_missing)
            }
        }
    }

    /** 停止正在进行的任务。 */
    fun stop(taskId: String) {
        if (!runner.cancelRunningTask(taskId)) {
            AppSnackbar.show(AiImplRes.string.ai_scheduled_ui_not_running)
        }
    }
}
