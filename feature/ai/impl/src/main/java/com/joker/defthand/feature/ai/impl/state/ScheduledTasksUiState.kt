package com.joker.defthand.feature.ai.impl.state


/** 定时任务列表页面阶段。 */
sealed interface ScheduledTasksUiState {
    /** 首帧加载中。 */
    data object Loading : ScheduledTasksUiState

    /** 已读取到任务集合，可能为空。 */
    data object Success : ScheduledTasksUiState

    /** 读取任务集合失败。 */
    data object Error : ScheduledTasksUiState
}

/** 定时任务详情页面阶段。 */
sealed interface ScheduledTaskDetailUiState {
    /** 加载中。 */
    data object Loading : ScheduledTaskDetailUiState

    /** 任务存在。 */
    data object Success : ScheduledTaskDetailUiState

    /** 任务不存在或已被删除。 */
    data object NotFound : ScheduledTaskDetailUiState
}

/** 定时任务编辑页面阶段。 */
sealed interface ScheduledTaskEditorUiState {
    /** 读取任务或套用模板中。 */
    data object Loading : ScheduledTaskEditorUiState

    /** 草稿可编辑。 */
    data object Ready : ScheduledTaskEditorUiState

    /** 待编辑的任务已不存在。 */
    data object NotFound : ScheduledTaskEditorUiState
}

/** 定时任务编辑页的模型下拉项。 */
/**
 * 定时任务编辑页的模型下拉项。
 *
 * @property id 模型或供应商配置标识，空字符串表示跟随全局默认模型
 * @property label 下拉项展示名称
 */
data class ScheduledTaskModelOption(
    val id: String,
    val label: String,
)