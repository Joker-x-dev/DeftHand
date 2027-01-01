package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.model.AiReplySuggestionAction
import com.joker.defthand.feature.ai.impl.model.AiToolActivity

/**
 * @param message 本轮可转换范围
 * @param actions 至少有一个可选步骤的目标格式
 */
internal data class TraceOffer(val message: String, val actions: List<AiReplySuggestionAction>) {
    /** 与转存表单共用实际步骤校验。 */
    companion object {
        /**
         * @param tools 助手消息中的工具轨迹
         * @return 仅屏幕操作显示转存提示，纯问答不提示
         */
        fun from(tools: List<AiToolActivity>): TraceOffer? {
            val steps = TraceSelection.prepare(tools, true)
            if (steps.isEmpty()) return null
            val recordings = steps.count { it.available }
            val rules = TraceSelection.prepare(tools, false).count { it.available }
            val actions = buildList {
                if (recordings > 0) add(AiReplySuggestionAction.CONVERT_TO_MACRO)
                if (rules > 0) add(AiReplySuggestionAction.CONVERT_TO_RULE)
            }
            val message = when {
                actions.isEmpty() -> "本次操作无法转存。" + steps.first().title.substringAfter(" · ")
                rules == 0 -> "可选 $recordings 步转为录制。没有能从快照唯一定位的点击或长按。"
                recordings == 0 -> "可选 $rules 步转为规则。录制缺少有效坐标。"
                else -> "可选择步骤保存为录制（$recordings 步）或规则（$rules 步）"
            }
            return TraceOffer(message, actions)
        }
    }
}
