package com.joker.defthand.navigation

/**
 * 定时任务通知的跳转约定。
 *
 * 通知由系统服务构建，点击后回到主 Activity 并按动作参数打开归档会话或任务详情。
 */
object ScheduledTaskDeepLink {
    /** 打开一次运行的归档会话。 */
    const val ACTION_OPEN_RUN = "com.joker.defthand.action.OPEN_SCHEDULED_RUN"

    /** 打开定时任务详情页。 */
    const val ACTION_OPEN_TASK = "com.joker.defthand.action.OPEN_SCHEDULED_TASK"

    /** 归档会话标识参数。 */
    const val EXTRA_CONVERSATION_KEY = "scheduled_conversation_key"

    /** 定时任务标识参数。 */
    const val EXTRA_TASK_ID = "scheduled_task_id"
}
