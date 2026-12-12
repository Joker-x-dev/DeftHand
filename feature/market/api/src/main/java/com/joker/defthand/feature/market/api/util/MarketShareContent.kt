package com.joker.defthand.feature.market.api.util

import com.joker.defthand.feature.rule.api.model.RawSubscription
import com.joker.defthand.feature.record.api.model.RecordMacro
import com.joker.defthand.feature.record.api.model.RecordPlanContent
import com.joker.defthand.feature.rule.api.model.SubscriptionJson5
import kotlinx.serialization.json.Json

/**
 * 市场方案正文构造工具。
 *
 * 规则方案提交 gkd 兼容的 JSON5 文本，录制方案提交步骤数组的 JSON 文本；
 * 两者都只包含方案内容本身，市场侧的身份信息（方案 ID、版本号、更新地址）由服务端写入。
 *
 * @author Joker.X
 */
object MarketShareContent {

    /** 录制正文编码器，跟随后端约定的严格 JSON。 */
    private val recordJson = Json {
        encodeDefaults = false
        explicitNulls = false
    }

    /**
     * 构造规则方案正文。
     *
     * 直接序列化订阅正文，保持规则组、类别与应用的原有结构，不解析成市场自定义结构。
     *
     * @param subscription 订阅正文
     * @return JSON5 文本
     * @author Joker.X
     */
    fun ruleContent(subscription: RawSubscription): String = SubscriptionJson5.encode(subscription)

    /**
     * 构造录制方案正文。
     *
     * 步骤坐标以屏幕百分比保存，与服务端市场回放口径一致。
     *
     * @param macro 录制宏
     * @return JSON 文本
     * @author Joker.X
     */
    fun recordContent(macro: RecordMacro): String = recordJson.encodeToString(
        RecordPlanContent(
            name = macro.name,
            steps = macro.steps,
        ),
    )

    /**
     * 录制宏的总时长。
     *
     * 按各步骤的手势时长与等待时长累加，页面用于展示录制规模。
     *
     * @param macro 录制宏
     * @return 总时长（毫秒）
     * @author Joker.X
     */
    fun recordDurationMillis(macro: RecordMacro): Long = macro.steps.sumOf { it.durationMs + it.delayMs }
}
