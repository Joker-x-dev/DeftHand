package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import com.joker.defthand.feature.ai.api.model.agent.ModelImage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 单个工具执行结果。
 *
 * 工具执行器与聚合器之间传递的结构化结果：[payload] 是回填给模型的 JSON 文本载体，
 * [sensitive] 表示本次结果是否禁止写入持久会话，[images] 与 [command] 直接透传给工具结果契约。
 * 成功载荷固定包含 ok=true，失败载荷固定包含 ok=false、code 与 message，使 Agent 主循环
 * 可以稳定读取成功标记与失败原因码。
 *
 * @author Joker.X
 */
internal data class AgentToolOutcome(
    val payload: JsonObject,
    val sensitive: Boolean = false,
    val images: List<ModelImage> = emptyList(),
    val command: String? = null,
) {

    companion object {

        /**
         * 构造成功结果。
         *
         * @param sensitive 结果是否为敏感内容
         * @param images 随结果返回给模型的图片附件
         * @param build 追加成功结果字段的构建块
         * @return 包含 ok=true 的成功结果
         * @author Joker.X
         */
        inline fun success(
            sensitive: Boolean = false,
            images: List<ModelImage> = emptyList(),
            build: JsonObjectBuilder.() -> Unit,
        ): AgentToolOutcome = AgentToolOutcome(
            payload = buildJsonObject {
                put("ok", true)
                build()
            },
            sensitive = sensitive,
            images = images,
        )

        /**
         * 构造失败结果。
         *
         * 失败载荷固定包含原因码与说明；`build` 用于补充模型处置所需的附加字段，
         * 例如精确替换的命中数量、记忆冲突时的当前版本，不用于承载异常文本。
         *
         * @param code 稳定的失败原因码，取值见 [AgentToolErrorCodes]
         * @param message 面向模型的失败说明
         * @param build 追加失败结果字段的构建块
         * @return 包含 ok=false 的失败结果
         * @author Joker.X
         */
        fun failure(
            code: String,
            message: String,
            build: JsonObjectBuilder.() -> Unit = {},
        ): AgentToolOutcome = AgentToolOutcome(
            payload = buildJsonObject {
                put("ok", false)
                put("code", code)
                put("message", message)
                build()
            },
        )
    }
}
