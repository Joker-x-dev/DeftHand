package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put
import com.joker.defthand.feature.ai.impl.component.message

/**
 * open_uri 工具参数。
 *
 * @param uri 确定有效的 URI
 * @author Joker.X
 */
@Serializable
internal data class OpenUriArguments(
    @SerialName("uri") val uri: String,
)

/**
 * 打开 URI 工具执行器。
 *
 * 把 URI 交给系统外部应用处理。空前缀、超长文本与控制字符按参数错误拒绝；scheme 缺失、
 * scheme 被禁止、没有应用可处理与系统拒绝打开分别返回独立原因码，不抛出异常。
 *
 * @param controller 应用检索与启动能力
 * @author Joker.X
 */
internal class OpenUriToolHandler(
    private val controller: AgentAppController,
) : AgentToolHandler<OpenUriArguments>(
    name = NAME,
    argumentsSerializer = OpenUriArguments.serializer(),
) {

    /**
     * 执行 URI 打开。
     *
     * @param arguments 已解码的工具参数
     * @return 工具执行结果
     * @author Joker.X
     */
    override suspend fun invoke(arguments: OpenUriArguments): AgentToolOutcome {
        val uri = arguments.uri.trim()
        if (uri.isEmpty()) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "uri 不能为空。",
            )
        }
        if (uri.length > MAX_URI_LENGTH) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "uri 超过 " + MAX_URI_LENGTH + " 个字符。",
            )
        }
        if (uri.any { character -> character.isISOControl() }) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "uri 包含控制字符，按无效参数拒绝。",
            )
        }
        return when (val result = withContext(Dispatchers.IO) { controller.openUri(uri) }) {
            is AgentUriOpen.Opened -> AgentToolOutcome.success {
                put("uri", uri)
                put("scheme", result.scheme)
                put("note", NOTE_OPEN_STATUS)
            }

            AgentUriOpen.Invalid -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.INVALID_ARGUMENTS,
                message = "URI 无法解析；检查 scheme 与转义后重试。",
            )

            AgentUriOpen.SchemeUnsupported -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.URI_SCHEME_UNSUPPORTED,
                message = "URI 缺少 scheme，或 scheme 不允许交给外部应用处理（file、javascript、data 等被禁止）。",
            ) {
                put("uri", uri)
            }

            AgentUriOpen.Unhandled -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.URI_UNHANDLED,
                message = "没有已安装应用声明可以处理该 URI；不要编造 URI，改用应用内工具完成。",
            ) {
                put("uri", uri)
            }

            AgentUriOpen.Rejected -> AgentToolOutcome.failure(
                code = AgentToolErrorCodes.URI_OPEN_REJECTED,
                message = "系统拒绝打开该 URI；检查目标应用是否已启用后重试。",
            ) {
                put("uri", uri)
            }
        }
    }

    /** 工具名与参数上限。 */
    companion object {

        /** 工具名，与工具目录声明一致。 */
        const val NAME = "open_uri"

        /** URI 长度上限。 */
        const val MAX_URI_LENGTH = 4_096

        /** 打开状态说明。 */
        const val NOTE_OPEN_STATUS =
            "请求已交给系统外部应用处理；是否进入目标页面需用 wait_for_package 或 observe_screen 确认。"
    }
}
