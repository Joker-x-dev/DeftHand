package com.joker.defthand.feature.ai.impl.runtime.convert

import com.joker.defthand.feature.ai.api.runtime.AiEngineProvider
import com.joker.defthand.feature.ai.api.runtime.AiResponse
import com.joker.defthand.feature.ai.api.runtime.AiRole
import com.joker.defthand.feature.ai.impl.runtime.prompt.Prompts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import com.joker.defthand.feature.ai.api.runtime.AiMessage

/**
 * 转换结果二次校验。
 *
 * 转换完成后，把任务、用户要求、**真实产物**与被排除的步骤交给模型，判断产物是否符合要求。
 * 例如用户要求"排除 ×2"，模型据此核对产物里是否仍含 `op_mul`/`digit_2`。
 *
 * 这是**语义自检**（不实际回放规则/宏），只作提示；模型未给出结论或调用失败时返回 null。
 *
 * @author Joker.X
 */
object AiConvertVerifier {

    /**
     * 校验结论。
     *
     * @param ok 产物是否符合任务与用户要求
     * @param reason 失败原因（通过时为空）
     * @author Joker.X
     */
    data class Verdict(val ok: Boolean, val reason: String)

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * 请求模型校验转换结果。
     *
     * @param engineProvider 推理引擎提供者（本次执行所用模型）
     * @param task 任务描述
     * @param userPrompt 用户提示词（可为空）
     * @param targetLabel 产物类型标签（如「保存为规则」）
     * @param result 产物逐条描述
     * @param dropped 被排除的步骤描述
     * @return 校验结论，失败或非法时为 null
     * @author Joker.X
     */
    suspend fun verify(
        engineProvider: AiEngineProvider,
        task: String,
        userPrompt: String,
        targetLabel: String,
        result: List<String>,
        dropped: List<String>,
    ): Verdict? = runCatching {
        val messages = listOf(
            AiMessage(AiRole.System, Prompts.convertVerify()),
            AiMessage(AiRole.User, buildPrompt(task, userPrompt, targetLabel, result, dropped)),
        )
        val response = engineProvider.current().chat(messages)
        if (response !is AiResponse.Success) {
            return@runCatching null
        }
        parse(response.content)
    }.onFailure { error ->
    }.getOrNull()

    /**
     * 构建校验提示。
     *
     * @param task 任务描述
     * @param userPrompt 用户要求
     * @param targetLabel 产物类型标签
     * @param result 产物逐条描述
     * @param dropped 被排除的步骤描述
     * @return 提示文本
     * @author Joker.X
     */
    private fun buildPrompt(
        task: String,
        userPrompt: String,
        targetLabel: String,
        result: List<String>,
        dropped: List<String>,
    ): String = buildString {
        append("任务：").append(task).append('\n')
        if (userPrompt.isNotBlank()) append("用户要求：").append(userPrompt.trim()).append('\n')
        append("产物类型：").append(targetLabel).append('\n')
        append("产物：\n").append(result.joinToString("\n")).append('\n')
        if (dropped.isNotEmpty()) {
            append("被排除的步骤：\n").append(dropped.joinToString("\n"))
        }
    }

    /**
     * 解析模型输出。
     *
     * @param content 模型输出
     * @return 校验结论，非法时为 null
     * @author Joker.X
     */
    internal fun parse(content: String): Verdict? {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { json.parseToJsonElement(content.substring(start, end + 1)).jsonObject }
            .getOrNull() ?: return null
        val ok = runCatching { obj["ok"]?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: return null
        val reason = runCatching { obj["reason"]?.jsonPrimitive?.contentOrNull }
            .getOrNull().orEmpty().trim()
        return Verdict(ok = ok, reason = reason)
    }

}
