package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.impl.runtime.action.AiAction
import com.joker.defthand.feature.ai.impl.runtime.action.ActionParser
import com.joker.defthand.feature.ai.api.model.AiStepEvent
import com.joker.defthand.feature.rule.api.model.RawSubscription

/**
 * AI 操作序列转规则（gkd 规则）。
 *
 * 规则靠**选择器**匹配，因此只有「元素点击」与「返回」能转换：
 * - `tap_element`（节点或 OCR 文本来源）→ `click` + 选择器（节点优先资源标识，OCR 退化为文本）；
 * - `back` → `back`；
 * - **含输入 / 坐标点击 / 滑动**的步骤无法转规则（gkd 规则不支持输入，坐标点击无可匹配节点）。
 *
 * 规则按线性前置链串联：`rule[i].preKeys = [rule[i-1].key]`。
 *
 * @author Joker.X
 */
object AiStepToRuleConverter {

    /**
     * 判断这批步骤能否转换为规则。
     *
     * @param steps 步骤记录
     * @return 可转换时为 true
     * @author Joker.X
     */
    /**
     * 列出无法转换为规则的步骤序号与原因。
     *
     * 规则只按选择器匹配：文本输入、坐标点击（视觉定位得到的元素）与滑动都没有可匹配的节点，
     * 需要把具体是第几步、为什么不能转告诉用户，才能让用户决定是否排除这段操作后重试。
     *
     * @param steps 步骤记录
     * @return 不支持项，全部可转换时为空列表
     * @author Joker.X
     */
    fun unsupportedReasons(steps: List<AiStepEvent>): List<String> {
        val reasons = ArrayList<String>()
        steps.forEachIndexed { index, step ->
            val ordinal = index + 1
            when (ActionParser.parse(step.modelOutput)) {
                // 元素点击缺少选择器时同样无法落地成规则。
                is AiAction.TapElement -> if (step.selector.isNullOrBlank()) {
                    reasons.add("第 $ordinal 步的点击目标无法生成选择器")
                }

                is AiAction.InputText -> reasons.add("第 $ordinal 步是文本输入")
                is AiAction.TapPoint -> reasons.add("第 $ordinal 步是按坐标点击（图片识别定位）")
                is AiAction.Swipe -> reasons.add("第 $ordinal 步是滑动")
                else -> Unit
            }
        }
        return reasons
    }

    fun canConvert(steps: List<AiStepEvent>): Boolean {
        var any = false
        for (step in steps) {
            when (ActionParser.parse(step.modelOutput)) {
                is AiAction.TapElement -> {
                    // 元素点击需能构建选择器（节点用资源标识，OCR 用文本）；无选择器则无法转规则。
                    if (step.selector.isNullOrBlank()) return false
                    any = true
                }

                AiAction.Back -> any = true
                // 输入 / 坐标点击 / 滑动 均无法转规则。
                is AiAction.TapPoint, is AiAction.InputText, is AiAction.Swipe -> return false
                else -> Unit
            }
        }
        return any
    }

    /**
     * 转换为订阅（gkd 规则）。
     *
     * @param task 任务描述（用于订阅/分组命名）
     * @param appId 目标应用包名
     * @param appName 目标应用名
     * @param steps 步骤记录
     * @return 订阅，无可转换步骤时为 null
     * @author Joker.X
     */
    fun convert(
        task: String,
        appId: String,
        appName: String?,
        steps: List<AiStepEvent>,
    ): RawSubscription? {
        val rules = ArrayList<RawSubscription.RawAppRule>(steps.size)
        var key = 0
        var prev: Int? = null
        for (step in steps) {
            val rule = when (ActionParser.parse(step.modelOutput)) {
                is AiAction.TapElement -> step.selector?.takeIf { it.isNotBlank() }?.let { selector ->
                    RawSubscription.RawAppRule(
                        key = key,
                        matches = listOf(selector),
                        action = "click",
                        preKeys = prev?.let { listOf(it) },
                    )
                }

                AiAction.Back -> RawSubscription.RawAppRule(
                    key = key,
                    action = "back",
                    preKeys = prev?.let { listOf(it) },
                )

                else -> null
            } ?: continue
            rules.add(rule)
            prev = key
            key++
        }
        if (rules.isEmpty()) return null
        return RawSubscription(
            id = System.currentTimeMillis(),
            name = "AI：$task",
            version = 1,
            apps = listOf(
                RawSubscription.RawApp(
                    id = appId,
                    name = appName,
                    groups = listOf(
                        RawSubscription.RawAppGroup(
                            key = 1,
                            name = task.take(30).ifBlank { "AI 规则" },
                            rules = rules,
                        )
                    ),
                )
            ),
        )
    }
}
