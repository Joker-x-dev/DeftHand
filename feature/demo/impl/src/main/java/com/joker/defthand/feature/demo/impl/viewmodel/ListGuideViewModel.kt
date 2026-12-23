package com.joker.defthand.feature.demo.impl.viewmodel

import androidx.lifecycle.viewModelScope
import com.joker.defthand.core.base.viewmodel.BaseViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.joker.defthand.feature.demo.api.R as DemoRes

/**
 * 基础行可组合的开关参数，声明顺序即面板顺序。
 * @param label 参数名称资源
 * @param slot COUI 参数名
 * @param initial 初始开关值
 */
internal enum class RowOption(val label: Int, val slot: String?, val initial: Boolean = false) {
    SUMMARY(DemoRes.string.guide_show_summary, "summary", true),
    LONG(DemoRes.string.guide_long, null),
    START(DemoRes.string.guide_start, "startAction", true),
    END(DemoRes.string.guide_end, "endActions", true),
    ICON(DemoRes.string.guide_icon, "endIcon"),
    DOT(DemoRes.string.guide_dot, "startBadge"),
    CLICK(DemoRes.string.guide_click, "onClick", true),
    SELECT(DemoRes.string.guide_select, "selected"),
    ENABLE(DemoRes.string.guide_enable, "enabled", true),
}

/** 可取消任务的单次执行阶段。 */
internal enum class ListTaskPhase {
    /** 等待开始。 */
    Idle,
    /** 等待结果。 */
    Running,
    /** 允许重试。 */
    Failed,
    /** 重置后才能再次启动。 */
    Completed,
}

/** 列表演示的交互事件。 */
internal enum class ListGuideAction {
    /** 请求切换状态。 */
    Toggle,
    /** 执行整组任务。 */
    RunGroup,
    /** 启动或重试单次任务。 */
    Start,
    /** 取消执行。 */
    Cancel,
    /** 模拟执行出错。 */
    Fail,
    /** 重置单次任务。 */
    Reset,
}

/** 列表行调参与独立于列表项组合生命周期的模拟任务。 */
@HiltViewModel
internal class ListGuideViewModel @Inject constructor() : BaseViewModel() {
    /** 单次任务阶段。 */
    private val phase = MutableStateFlow(ListTaskPhase.Idle)
    /** 单次任务只读阶段。 */
    val taskPhase = phase.asStateFlow()
    /** 可重复执行的整组任务阶段。 */
    private val group = MutableStateFlow(ListTaskPhase.Idle)
    /** 整组任务只读阶段。 */
    val groupPhase = group.asStateFlow()
    /** 状态切换完成后的开关值。 */
    private val activeSwitch = MutableStateFlow(false)
    /** 开关当前值。 */
    val switchValue = activeSwitch.asStateFlow()
    /** 异步切换期间禁止重复启动。 */
    private val switching = MutableStateFlow(false)
    /** 开关执行状态。 */
    val switchRunning = switching.asStateFlow()
    /** 取消和重试时终止旧计时，防止旧结果覆盖新任务。 */
    private var pending: Job? = null

    /**
     * 处理演示事件，各任务独立计时。
     * @param action 触发的交互
     */
    fun perform(action: ListGuideAction) {
        when (action) {
            ListGuideAction.Toggle -> {
                if (switching.value) return
                switching.value = true
                viewModelScope.launch {
                    delay(800)
                    activeSwitch.value = !activeSwitch.value
                    switching.value = false
                }
            }
            ListGuideAction.RunGroup -> {
                if (group.value == ListTaskPhase.Running) return
                group.value = ListTaskPhase.Running
                viewModelScope.launch {
                    delay(900)
                    group.value = ListTaskPhase.Completed
                }
            }
            ListGuideAction.Start -> {
                if (phase.value != ListTaskPhase.Idle && phase.value != ListTaskPhase.Failed) return
                phase.value = ListTaskPhase.Running
                pending = viewModelScope.launch {
                    delay(2500)
                    phase.value = ListTaskPhase.Completed
                }
            }
            ListGuideAction.Cancel, ListGuideAction.Fail, ListGuideAction.Reset -> {
                // 退出动画期间的旧回调不能覆盖完成态或失败态。
                if (action != ListGuideAction.Reset && phase.value != ListTaskPhase.Running) return
                pending?.cancel()
                pending = null
                phase.value = if (action == ListGuideAction.Fail) ListTaskPhase.Failed else ListTaskPhase.Idle
            }
        }
    }

    /** 默认启用的参数 */
    private val defaults = RowOption.entries.filter { it.initial }.toSet()
    /** 当前启用的参数 */
    private val active = MutableStateFlow(defaults)
    /** 预览行开关集合 */
    val options = active.asStateFlow()
    /** 尾部徽标索引 */
    private val badgeIndex = MutableStateFlow(0)
    /** 面板徽标选项 */
    val badge = badgeIndex.asStateFlow()

    /**
     * 切换预览参数。
     * @param option 目标参数
     * @param checked 是否启用
     */
    fun toggle(option: RowOption, checked: Boolean) {
        active.value = if (checked) active.value + option else active.value - option
    }

    /**
     * 选择徽标样式。
     * @param index 菜单索引
     */
    fun selectBadge(index: Int) {
        badgeIndex.value = index
    }

    /** 恢复默认展示。 */
    fun reset() {
        active.value = defaults
        badgeIndex.value = 0
    }
}
