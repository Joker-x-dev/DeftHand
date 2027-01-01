package com.joker.defthand.feature.ai.impl.runtime.agent.tool.executor
import com.joker.defthand.feature.ai.impl.component.message

/**
 * 文件工具执行环境校验。
 *
 * 文件工具只运行在 Android 宿主环境：路径解析、工作目录与身份都落到应用自身可访问的沙箱，
 * 不存在 guest Linux 环境或 root 身份的文件通道。参数中的 `environment` 与 `identity` 保留在
 * Schema 中与终端工具对齐，实际身份固定为应用用户，结果载荷报告生效身份，避免模型误判权限。
 *
 * @author Joker.X
 */
internal object AgentFileToolEnvironment {

    /** Android 宿主环境标识。 */
    const val ANDROID = "android"

    /** 生效的执行身份。 */
    const val EFFECTIVE_IDENTITY = "user"

    /**
     * 校验执行环境。
     *
     * @param environment 请求的环境标识
     * @param identity 请求身份，省略时使用应用身份
     * @return 环境不受支持时的失败结果，支持时为 null
     * @author Joker.X
     */
    fun failureFor(environment: String?, identity: String? = null): AgentToolOutcome? {
        if (!identity.isNullOrBlank() && identity != EFFECTIVE_IDENTITY) {
            return AgentToolOutcome.failure(
                code = AgentToolErrorCodes.ENVIRONMENT_UNSUPPORTED,
                message = "文件工具只允许应用身份 user，无法切换执行身份。",
            )
        }
        if (environment.isNullOrBlank() || environment == ANDROID) return null
        return AgentToolOutcome.failure(
            code = AgentToolErrorCodes.ENVIRONMENT_UNSUPPORTED,
            message = "文件工具只支持 Android 宿主环境，environment=" + environment + " 不可用；省略该参数或传 android。",
        )
    }
}
