package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message
import com.joker.defthand.feature.ai.impl.markdown.text
/**
 * 读取剪贴板工具执行器。
 *
 * 剪贴板内容属于个人数据，结果标记为敏感，原始文本不写入持久会话。空剪贴板与读取失败分别返回，
 * 避免模型把权限限制当成内容为空。
 *
 * @param gateway 动作执行接口
 * @author Joker.X
 */
internal class GetClipboardToolHandler(
    private val gateway: AgentToolActionGateway,
) : AgentToolHandler<EmptyArguments>(
    name = NAME,
    argumentsSerializer = EmptyArguments.serializer(),
) {

    /**
     * 执行剪贴板读取。
     *
     * @param arguments 空参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: EmptyArguments): AgentToolOutcome =
        when (val read = gateway.readClipboard()) {
            is AgentClipboardRead.Text -> AgentToolOutcome.success(sensitive = true) {
                put("text", read.value)
                put("length", read.value.length)
                put("empty", false)
            }

            AgentClipboardRead.Empty -> AgentToolOutcome.success(sensitive = true) {
                put("text", "")
                put("length", 0)
                put("empty", true)
            }

            AgentClipboardRead.Unavailable -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.CLIPBOARD_UNAVAILABLE,
                message = "剪贴板不可读；Android 10 起后台应用读取剪贴板受限。",
            )
        }

    /** 工具名。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "get_clipboard"
    }
}
