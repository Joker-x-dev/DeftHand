package com.joker.defthand.feature.rule.api.model

import android.content.ComponentName

/** 界面切换记录的批处理阈值。 */
private const val ACTIVITY_LOG_BATCH_SIZE = 16

/**
 * 顶层活动信息。
 *
 * [number] 表示同一界面连续收到的事件次数，用于识别倒计时等持续变化的界面。
 *
 * @param appId 应用包名
 * @param activityId 界面名
 * @param number 连续事件次数
 * @author Joker.X
 */
data class TopActivity(
    val appId: String = "",
    val activityId: String? = null,
    val number: Int = 0,
) {
    /** 去掉应用包名前缀的界面名。 */
    val shortActivityId: String?
        get() = if (activityId != null && activityId.startsWith(appId)) {
            activityId.substring(appId.length)
        } else {
            activityId
        }

    /**
     * 生成用于日志的活动描述。
     *
     * @return 活动描述
     * @author Joker.X
     */
    fun format(): String = "$appId/$shortActivityId/$number"

    /**
     * 判断是否与给定应用和界面相同。
     *
     * @param appId 应用包名
     * @param activityId 界面名
     * @return 相同时为 true
     * @author Joker.X
     */
    fun sameAs(appId: String, activityId: String?): Boolean =
        this.appId == appId && this.activityId == activityId

    /**
     * 判断是否与给定组件相同。
     *
     * @param componentName 组件名
     * @return 相同时为 true
     * @author Joker.X
     */
    fun sameAs(componentName: ComponentName): Boolean =
        appId == componentName.packageName && activityId == componentName.className
}
