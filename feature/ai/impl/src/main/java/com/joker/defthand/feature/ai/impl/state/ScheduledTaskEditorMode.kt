package com.joker.defthand.feature.ai.impl.state

/**
 * 定时任务编辑页的进入模式。
 *
 * 模式只由导航参数中的任务标识决定，新建空白任务与套用模板均属于新建模式。
 */
internal enum class ScheduledTaskEditorMode {
    /** 新建任务，包含空白任务与套用模板。 */
    Create,

    /** 编辑已有任务。 */
    Edit;

    /** 是否在编辑已有任务，页面标题与保存行为共用该判断。 */
    val isEditing: Boolean get() = this == Edit

    companion object {
        /**
         * 由导航参数中的任务标识解析编辑模式。
         *
         * @param taskId 待编辑任务标识，空字符串或空白表示新建
         * @return 携带非空任务标识时为编辑模式，其余为新建模式
         */
        fun fromTaskId(taskId: String): ScheduledTaskEditorMode =
            if (taskId.isNotBlank()) Edit else Create
    }
}
