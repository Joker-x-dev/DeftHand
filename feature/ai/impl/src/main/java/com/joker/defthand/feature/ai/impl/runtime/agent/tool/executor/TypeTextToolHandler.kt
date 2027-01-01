package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * type_text 工具参数。
 *
 * @param text 要写入的文本
 * @param mode 写入方式
 * @param index 可选的输入节点编号，仅 replace 可用
 * @param observationId 与 [index] 来自同一次观察的快照标识
 * @param submit 写入后是否按输入法回车提交
 * @author Joker.X
 */
@Serializable
internal data class TypeTextArguments(
    val text: String,
    val mode: AgentTextMode = AgentTextMode.REPLACE,
    val index: Int? = null,
    @SerialName("observation_id")
    val observationId: String? = null,
    val submit: Boolean = false,
)

/**
 * 文本写入工具执行器。
 *
 * 指定节点时先解析快照节点并校验其可输入性，未指定时写入当前输入焦点；写入结果包含读回校验与
 * 提交状态，文本本身不回填，避免输入内容经工具结果扩散。
 *
 * @param resolver 节点目标解析器
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class TypeTextToolHandler(
    private val resolver: AgentNodeTargetResolver,
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<TypeTextArguments>(
    name = NAME,
    argumentsSerializer = TypeTextArguments.serializer(),
) {

    /**
     * 执行文本写入。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: TypeTextArguments): AgentToolOutcome {
        if (arguments.text.length > MAX_TEXT_CHARS) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "文本长度超过 " + MAX_TEXT_CHARS + " 个字符；分段写入或改用 set_clipboard。",
            )
        }
        if (arguments.index == null && arguments.observationId != null) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "observation_id 仅在指定 index 时使用；去掉该参数或补充 index。",
            )
        }
        val target = if (arguments.index == null) {
            null
        } else {
            if (arguments.mode == AgentTextMode.APPEND) {
                return AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                    message = "指定 index 时只支持 mode=replace；追加写入使用当前输入焦点。",
                )
            }
            val observationId = arguments.observationId.orEmpty()
            if (observationId.isBlank()) {
                return AgentToolOutcome.failure(
                    code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                    message = "指定 index 时必须同时传入同一次观察的 observation_id。",
                )
            }
            when (val outcome = resolver.resolve(arguments.index, observationId)) {
                is AgentNodeTargetOutcome.Found -> if (outcome.node.editable) {
                    outcome.node
                } else {
                    return AgentToolOutcome.failure(
                        code = AgentToolErrorCodes.NODE_INVALID,
                        message = "编号为 " + outcome.node.index + " 的节点不是输入框。",
                    )
                }

                is AgentNodeTargetOutcome.Missing ->
                    return AgentToolOutcome.failure(outcome.code, outcome.message)
            }
        }
        val field = target ?: gateway.currentNodes()?.singleOrNull { it.focused && it.editable }
        val display = if (field != null && !field.secret) gateway.screenSize() else null
        return when (val applied = gateway.inputText(arguments.text, arguments.mode, target)) {
            is AgentTextInputResult.Applied -> {
                val submitted = arguments.submit && gateway.pressEnter()
                AgentToolOutcome.success(sensitive = field?.secret == true) {
                    if (field != null && display != null) {
                        put("screen", display.traceSize())
                        put("x", field.centerX.toInt())
                        put("y", field.centerY.toInt())
                    }
                    put("mode", arguments.mode.name.lowercase())
                    put("verified", applied.verified)
                    put("submitted", submitted)
                    put("length", arguments.text.length)
                }
            }

            AgentTextInputResult.NoTarget -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.TEXT_INPUT_UNAVAILABLE,
                message = "没有可写入的输入框；先点击目标输入框再写入。",
            )

            AgentTextInputResult.Rejected -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACTION_FAILED,
                message = "输入框拒绝了文本写入。",
            )

            AgentTextInputResult.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ACCESSIBILITY_UNAVAILABLE,
                message = "无障碍服务未连接，文本无法写入。",
            )
        }
    }

    /** 工具名与文本上限。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "type_text"

        /** 单次写入的文本长度上限。 */
        const val MAX_TEXT_CHARS = 4_000
    }
}
