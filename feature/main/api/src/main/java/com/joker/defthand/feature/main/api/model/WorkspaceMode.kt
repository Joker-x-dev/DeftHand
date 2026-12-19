package com.joker.defthand.feature.main.api.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.joker.defthand.feature.main.api.R as MainRes
import com.joker.defthand.core.resource.R as CoreRes

/**
 * 首页容器承载的工作模式。
 *
 * 同一时刻只有一种模式可见，切换模式只改变容器显示哪一页，不重建页面之外的状态。
 *
 * @param titleResId 模式名称资源 ID
 * @param descResId 模式说明资源 ID
 * @param iconResId 模式图标资源 ID
 * @author Joker.X
 */
enum class WorkspaceMode(
    @param:StringRes val titleResId: Int,
    @param:StringRes val descResId: Int,
    @param:DrawableRes val iconResId: Int,
) {
    /** AI 对话：描述一句话，由 AI 规划并执行。 */
    AI(
        titleResId = MainRes.string.workspace_mode_ai,
        descResId = MainRes.string.workspace_mode_ai_desc,
        iconResId = CoreRes.drawable.ic_tabler_sparkles,
    ),

    /** 规则模式：订阅与人编写的条件-动作规则。 */
    RULE(
        titleResId = MainRes.string.workspace_mode_rule,
        descResId = MainRes.string.workspace_mode_rule_desc,
        iconResId = MainRes.drawable.ic_tabler_route,
    ),

    /** 录制模式：录一遍操作，存成可复用的宏。 */
    RECORD(
        titleResId = MainRes.string.workspace_mode_record,
        descResId = MainRes.string.workspace_mode_record_desc,
        iconResId = CoreRes.drawable.ic_tabler_circle_dot,
    ),

    /** 语音操控模式：连续说出指令，由设备执行并反馈。 */
    VOICE_CONTROL(
        titleResId = MainRes.string.workspace_mode_voice_control,
        descResId = MainRes.string.workspace_mode_voice_control_desc,
        iconResId = MainRes.drawable.ic_tabler_microphone,
    );

    /**
     * 进入市场页时默认选中的子标签序号。
     *
     * 市场页子标签顺序为「录制、规则」，与本枚举顺序不同，需要显式映射。
     * 0 为录制、1 为规则；AI 与语音操控模式不提供市场入口，回落到录制。
     */
    val marketTabOrdinal: Int
        get() = when (this) {
            RULE -> 1
            RECORD -> 0
            AI -> 0
            VOICE_CONTROL -> 0
        }

    companion object {

        /**
         * 按持久化值解析模式。
         *
         * @param value 持久化的模式序号
         * @return 命中的模式，越界时回落到 AI 模式
         * @author Joker.X
         */
        fun fromValue(value: Int): WorkspaceMode =
            entries.firstOrNull { it.ordinal == value } ?: AI
    }
}
