package com.joker.defthand.feature.voicecontrol.impl.data.auth

/**
 * ChatGPT 登录结果。
 *
 * @author Joker.X
 */
internal sealed interface VoiceControlLoginResult {

    /** 登录完成，令牌已加密保存。 */
    data object Success : VoiceControlLoginResult

    /** 用户在授权页取消或授权页返回错误。 */
    data object Cancelled : VoiceControlLoginResult

    /** 等待授权回调或返回应用超时。 */
    data object Timeout : VoiceControlLoginResult

    /** 设备上没有可处理授权地址的浏览器。 */
    data object BrowserUnavailable : VoiceControlLoginResult

    /** 本地回调端口被占用。 */
    data object PortUnavailable : VoiceControlLoginResult

    /** 授权回调阶段网络异常。 */
    data object NetworkError : VoiceControlLoginResult

    /** 令牌交换失败，携带服务端状态码。 */
    data class ExchangeFailed(val statusCode: Int) : VoiceControlLoginResult

    /** 令牌响应格式或内容无效。 */
    data object TokenInvalid : VoiceControlLoginResult
}

/**
 * 语音操控登录错误类型，用于页面展示。
 *
 * @author Joker.X
 */
internal enum class VoiceControlLoginError {

    /** 用户取消或授权页返回错误。 */
    CANCELLED,

    /** 授权超时。 */
    TIMEOUT,

    /** 没有可用浏览器。 */
    BROWSER_UNAVAILABLE,

    /** 本地回调端口被占用。 */
    PORT_UNAVAILABLE,

    /** 网络异常。 */
    NETWORK,

    /** 服务端拒绝令牌交换或刷新。 */
    EXCHANGE_FAILED,

    /** 令牌响应无效。 */
    TOKEN_INVALID,
}

/**
 * 语音操控授权异常。
 *
 * @param message 异常说明，仅用于本地诊断，不包含令牌内容
 * @author Joker.X
 */
internal sealed class VoiceControlAuthException(message: String) : Exception(message) {

    /** 当前没有登录会话。 */
    data object NotLoggedIn : VoiceControlAuthException("Not signed in")

    /** 令牌交换或刷新被服务端拒绝。 */
    data class ExchangeFailed(val statusCode: Int) : VoiceControlAuthException("Token exchange failed: $statusCode")

    /** 本地会话无法解密或格式无效。 */
    data object InvalidSession : VoiceControlAuthException("Invalid session")
}

/**
 * 语音操控账号仓库。
 *
 * 提供 ChatGPT 登录、退出、会话恢复与访问令牌读取；令牌只在本模块内流转。
 *
 * @author Joker.X
 */
internal interface VoiceControlAuthRepository {

    /** 是否持有可用登录会话。 */
    val signedIn: kotlinx.coroutines.flow.StateFlow<Boolean>

    /** 从加密存储恢复登录状态。 */
    suspend fun restoreSession()

    /**
     * 通过系统浏览器完成 ChatGPT OAuth 登录。
     *
     * @param switching 是否强制重新选择账号
     * @return 登录结果
     */
    suspend fun login(switching: Boolean = false): VoiceControlLoginResult

    /** 退出登录并清除本地凭据与密钥。 */
    suspend fun logout()

    /**
     * 读取访问令牌，过期或强制刷新时使用刷新令牌换取新令牌。
     *
     * @param forceRefresh 是否跳过有效期直接刷新
     * @return 可用的访问令牌
     * @throws VoiceControlAuthException 无会话或刷新失败
     */
    suspend fun accessToken(forceRefresh: Boolean = false): String
}
