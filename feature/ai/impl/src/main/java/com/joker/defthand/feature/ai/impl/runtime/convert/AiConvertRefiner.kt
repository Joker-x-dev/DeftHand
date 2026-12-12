package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.api.model.AiStepEvent
import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiRole
import com.joker.defthand.feature.ai.impl.runtime.prompt.Prompts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * AI 辅助转换：用本次执行所选的模型，为机械转换结果**调整等待时长、取舍步骤**。
 *
 * 只做"想"的部分（时长/取舍），**坐标与文本一律沿用记录**，模型不得编造；名称由用户填写。
 * 支持用户提示词：用户可要求"只保留某类操作"，模型据此把无关步骤（如导航）列入 `drop`。
 * 输出非法或调用失败时回退为机械转换结果（返回 null）。
 *
 * @author Joker.X
 */
object AiConvertRefiner {

    /** 等待时长取值范围（毫秒）。 */
    /** 名称最大长度：越短越好读，超出按字符截断。 */
    private const val NAME_MAX_LENGTH = 12

    private const val MIN_DELAY_MILLIS = 100L
    private const val MAX_DELAY_MILLIS = 3000L

    /**
     * 模型给出的调整建议。
     *
     * @param delays 步骤序号 → 等待时长（毫秒）
     * @param drop 建议删除的步骤序号
     * @param name 录制或规则的名称：用户指定时原样采用，未指定时由模型概括
     * @author Joker.X
     */
    data class Refinement(
        val delays: Map<Int, Long>,
        val drop: Set<Int>,
        val name: String = "",
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * 请求模型对转换结果做调整。
     *
     * @param engineProvider 推理引擎提供者（本次执行所用模型）
     * @param task 任务描述
     * @param steps 步骤记录（按顺序，序号从 1 开始）
     * @param userPrompt 用户提示词，非空时按用户要求筛选/优化步骤
     * @param skillGuidance 技能正文，作为整理规则的系统提示
     * @return 调整建议，失败或非法时为 null
     * @author Joker.X
     */
    suspend fun refine(
        engineProvider: AiEngineProvider,
        task: String,
        steps: List<AiStepEvent>,
        userPrompt: String,
        skillGuidance: String = "",
    ): Refinement? = runCatching {
        val messages = listOf(
            AiMessage(AiRole.System, refineSystemPrompt(skillGuidance)),
            AiMessage(AiRole.User, buildUserPrompt(task, steps, userPrompt)),
        )
        val response = engineProvider.current().chat(messages)
        if (response !is AiResponse.Success) {
            return@runCatching null
        }
        // 记录提示词与模型原始输出，转换筛选异常时据此定性（是模型没给 drop，还是解析丢了建议）。
        val refined = parse(response.content, steps.size)
        refined
    }.onFailure { error ->
        // 解析或调用异常必须可见，避免静默回退为全量。
    }.getOrNull()

    /**
     * 组装整理提示。
     *
     * 技能正文说明这段操作该怎么取舍，输出格式由资源模板给出，两者拼接后交给模型。
     *
     * @param skillGuidance 技能正文
     * @return 系统提示
     * @author Joker.X
     */
    private fun refineSystemPrompt(skillGuidance: String): String {
        val format = Prompts.convertRefine()
        if (skillGuidance.isBlank()) return format
        return skillGuidance + "\n\n" + format
    }

    /**
     * 构建用户提示。
     *
     * @param task 任务描述
     * @param steps 步骤记录
     * @param userPrompt 用户提示词
     * @return 提示文本
     * @author Joker.X
     */
    private fun buildUserPrompt(task: String, steps: List<AiStepEvent>, userPrompt: String): String =
        buildString {
            append("任务：").append(task).append('\n')
            if (userPrompt.isNotBlank()) {
                append("用户特殊要求：").append(userPrompt.trim()).append('\n')
            }
            append("操作步骤（序号 / 动作 / 执行后界面稳定时间ms）：\n")
            steps.forEachIndexed { index, step ->
                append(index + 1).append(". ")
                    .append(step.actionDescription.ifBlank { step.modelOutput.take(40) })
                    .append(" / ").append(step.settleMs).append("ms\n")
            }
        }

    /**
     * 解析模型输出。
     *
     * @param content 模型输出
     * @param stepCount 步骤数量
     * @return 调整建议，非法时为 null
     * @author Joker.X
     */
    internal fun parse(content: String, stepCount: Int): Refinement? {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { json.parseToJsonElement(content.substring(start, end + 1)).jsonObject }
            .getOrNull() ?: return null
        val delays = HashMap<Int, Long>()
        (obj["delays"] as? JsonObject)?.forEach { (key, value) ->
            val index = key.toIntOrNull() ?: return@forEach
            val delay = runCatching { value.jsonPrimitive.longOrNull }.getOrNull() ?: return@forEach
            if (index in 1..stepCount) delays[index] = delay.coerceIn(MIN_DELAY_MILLIS, MAX_DELAY_MILLIS)
        }
        val drop = HashSet<Int>()
        // drop 是数组，需逐个按整数解析；非数组或非整数项一律忽略，避免解析异常导致整份建议作废。
        (obj["drop"] as? JsonArray)?.forEach { item ->
            val index = runCatching { item.jsonPrimitive.intOrNull }.getOrNull() ?: return@forEach
            if (index in 1..stepCount) drop.add(index)
        }
        // 名称同样交给模型：用户指定时原样保留，未指定时概括这段操作。
        val name = (obj["name"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.contentOrNull
            ?.trim()
            ?.take(NAME_MAX_LENGTH)
            .orEmpty()
        return Refinement(delays = delays, drop = drop, name = name)
    }

}
