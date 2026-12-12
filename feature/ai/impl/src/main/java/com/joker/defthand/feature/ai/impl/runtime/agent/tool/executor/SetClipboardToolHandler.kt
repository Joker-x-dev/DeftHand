package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * set_clipboard 工具参数。
 *
 * @param text 要写入剪贴板的文本
 * @author Joker.X
 */
@Serializable
internal data class SetClipboardArguments(
    val text: String,
)

/**
 * 写入剪贴板工具执行器。
 *
 * 写入成功只回填字符数，不回显剪贴板内容。
 *
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class SetClipboardToolHandler(
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<SetClipboardArguments>(
    name = NAME,
    argumentsSerializer = SetClipboardArguments.serializer(),
) {

    /**
     * 执行剪贴板写入。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: SetClipboardArguments): AgentToolOutcome {
        if (arguments.text.length > MAX_TEXT_CHARS) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "文本长度超过 " + MAX_TEXT_CHARS + " 个字符。",
            )
        }
        if (!gateway.writeClipboard(arguments.text)) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLIPBOARD_UNAVAILABLE,
                message = "剪贴板写入失败。",
            )
        }
        return AgentToolOutcome.success {
            put("length", arguments.text.length)
        }
    }

    /** 工具名与文本上限。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "set_clipboard"

        /** 单次写入的文本长度上限。 */
        const val MAX_TEXT_CHARS = 20_000
    }
}
