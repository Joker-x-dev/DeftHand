package com.joker.defthand.feature.voicecontrol.impl.data.auth

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import com.joker.defthand.core.service.window.WindowRuntime
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * ChatGPT OAuth 账号仓库实现。
 *
 * 使用 Authorization Code + PKCE 流程：应用通过系统浏览器打开授权页，
 * 本地回环端口接收一次性回调码，应用回到前台后交换令牌并加密保存。
 *
 * @param context 应用上下文，用于拉起系统浏览器
 * @param credentialStore 加密凭据存储
 * @author Joker.X
 */
@Singleton
internal class ChatGptAuthRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val credentialStore: VoiceControlCredentialStore,
) : VoiceControlAuthRepository {

    /** 登录状态可变状态源。 */
    private val mutableSignedIn = MutableStateFlow(false)

    /** 对外暴露的登录状态。 */
    override val signedIn: StateFlow<Boolean> = mutableSignedIn.asStateFlow()

    /** 从加密存储恢复登录状态。 */
    override suspend fun restoreSession() {
        val hasSession = withContext(Dispatchers.IO) { credentialStore.read() != null }
        mutableSignedIn.value = hasSession
    }

    /** 通过系统浏览器完成 ChatGPT OAuth 登录。 */
    override suspend fun login(switching: Boolean): VoiceControlLoginResult = withContext(Dispatchers.IO) {
        val state = VoiceControlOAuthPkce.randomToken()
        val verifier = VoiceControlOAuthPkce.randomToken()
        val challenge = VoiceControlOAuthPkce.challenge(verifier)
        val authorizeUrl = VoiceControlOAuthPkce.buildAuthorizeUrl(state, challenge, switching)
        val code = when (val codeResult = receiveCode(authorizeUrl, state)) {
            is AuthorizationCodeResult.Received -> codeResult.code
            is AuthorizationCodeResult.Failed -> {
                return@withContext when (codeResult.reason) {
                    CallbackFailureReason.CANCELLED -> VoiceControlLoginResult.Cancelled
                    CallbackFailureReason.TIMEOUT -> VoiceControlLoginResult.Timeout
                    CallbackFailureReason.BROWSER_UNAVAILABLE -> VoiceControlLoginResult.BrowserUnavailable
                    CallbackFailureReason.PORT_UNAVAILABLE -> VoiceControlLoginResult.PortUnavailable
                    CallbackFailureReason.NETWORK_ERROR -> VoiceControlLoginResult.NetworkError
                }
            }
        }
        // 浏览器位于前台期间系统可能限制后台网络，等待应用回到前台后再交换令牌。
        val returned = withTimeoutOrNull(ChatGptOAuthConfig.FOREGROUND_TIMEOUT_MS) {
            WindowRuntime.appForegroundFlow.first { it }
        } != null
        if (!returned) return@withContext VoiceControlLoginResult.Timeout
        val response = runCatching {
            exchange(
                fields = mapOf(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "redirect_uri" to ChatGptOAuthConfig.REDIRECT_URI,
                    "code_verifier" to verifier,
                ),
                fallbackRefreshToken = null,
            )
        }
        response.fold(
            onSuccess = { session ->
                credentialStore.write(session)
                mutableSignedIn.value = true
                VoiceControlLoginResult.Success
            },
            onFailure = { failure ->
                when (failure) {
                    is VoiceControlAuthException.ExchangeFailed ->
                        VoiceControlLoginResult.ExchangeFailed(failure.statusCode)
                    is VoiceControlAuthException.InvalidSession -> VoiceControlLoginResult.TokenInvalid
                    else -> VoiceControlLoginResult.NetworkError
                }
            },
        )
    }

    /** 退出登录并清除本地凭据与密钥。 */
    override suspend fun logout() {
        withContext(Dispatchers.IO) {
            credentialStore.clear()
            mutableSignedIn.value = false
        }
    }

    /** 读取访问令牌，过期或强制刷新时换取新令牌。 */
    override suspend fun accessToken(forceRefresh: Boolean): String = withContext(Dispatchers.IO) {
        val session = credentialStore.read() ?: throw VoiceControlAuthException.NotLoggedIn
        if (!forceRefresh && session.isUsable()) return@withContext session.accessToken
        val refreshed = exchange(
            fields = mapOf(
                "grant_type" to "refresh_token",
                "refresh_token" to session.refreshToken,
            ),
            fallbackRefreshToken = session.refreshToken,
        )
        runCatching { credentialStore.write(refreshed) }
        refreshed.accessToken
    }

    /** 授权回调失败原因。 */
    private enum class CallbackFailureReason {
        CANCELLED, TIMEOUT, BROWSER_UNAVAILABLE, PORT_UNAVAILABLE, NETWORK_ERROR
    }

    /** 授权回调结果。 */
    private sealed interface AuthorizationCodeResult {
        /** 收到有效授权码。 */
        data class Received(val code: String) : AuthorizationCodeResult
        /** 授权未完成。 */
        data class Failed(val reason: CallbackFailureReason) : AuthorizationCodeResult
    }

    /** 启动浏览器并等待本地回环回调。 */
    private suspend fun receiveCode(authorizeUrl: String, state: String): AuthorizationCodeResult {
        val server = runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("127.0.0.1", ChatGptOAuthConfig.CALLBACK_PORT))
            }
        }.getOrElse {
            return AuthorizationCodeResult.Failed(CallbackFailureReason.PORT_UNAVAILABLE)
        }
        try {
            val opened = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authorizeUrl))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            if (opened.isFailure || opened.exceptionOrNull() is ActivityNotFoundException) {
                return AuthorizationCodeResult.Failed(CallbackFailureReason.BROWSER_UNAVAILABLE)
            }
            val deadline = SystemClock.elapsedRealtime() + ChatGptOAuthConfig.CALLBACK_TIMEOUT_MS
            while (true) {
                currentCoroutineContext().ensureActive()
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0L) {
                    return AuthorizationCodeResult.Failed(CallbackFailureReason.TIMEOUT)
                }
                val socket = try {
                    // 短超时循环同时承担取消响应与总超时判断。
                    server.soTimeout = remaining.coerceAtMost(1_000L).toInt().coerceAtLeast(1)
                    server.accept()
                } catch (failure: SocketTimeoutException) {
                    continue
                } catch (failure: SocketException) {
                    return if (server.isClosed) {
                        AuthorizationCodeResult.Failed(CallbackFailureReason.CANCELLED)
                    } else {
                        AuthorizationCodeResult.Failed(CallbackFailureReason.NETWORK_ERROR)
                    }
                }
                val result = handleCallbackConnection(socket, state)
                if (result != null) return result
            }
        } finally {
            runCatching { server.close() }
        }
    }

    /** 处理单个本地回调连接，返回 null 表示忽略并继续等待。 */
    private fun handleCallbackConnection(socket: Socket, state: String): AuthorizationCodeResult? {
        socket.use { connection ->
            val line = runCatching {
                connection.soTimeout = 3000
                val input = connection.getInputStream().buffered()
                buildString {
                    while (length < 16384) {
                        val c = input.read()
                        if (c < 0 || c == '\n'.code) break
                        append(c.toChar())
                    }
                }
            }.getOrNull() ?: return null
            // 请求行格式：GET /auth/callback?... HTTP/1.1
            val parts = line.split(" ")
            if (parts.size < 2) return null
            val target = parts[1]
            val queryIndex = target.indexOf('?')
            val path = if (queryIndex >= 0) target.substring(0, queryIndex) else target
            if (path != "/auth/callback") return null
            val query = if (queryIndex >= 0) target.substring(queryIndex + 1) else ""
            val params = VoiceControlOAuthPkce.parseQuery(query)
            if (params["state"] != state) return null
            val code = params["code"]?.takeIf { it.isNotBlank() && params["error"] == null }
            // 回调页只展示固定提示，不转发任何参数或其他地址。
            val body = if (code != null) {
                "Return to DeftHand to finish signing in. You can close this tab."
            } else {
                "Sign-in was cancelled. You can close this tab."
            }
            runCatching {
                val bytes = body.toByteArray()
                val header = "HTTP/1.1 200 OK\r\nCache-Control: no-store\r\n" +
                    "Referrer-Policy: no-referrer\r\nContent-Type: text/plain; charset=utf-8\r\n" +
                    "Connection: close\r\nContent-Length: ${bytes.size}\r\n\r\n"
                val output = connection.getOutputStream()
                output.write(header.toByteArray())
                output.write(bytes)
                output.flush()
            }
            return if (code != null) {
                AuthorizationCodeResult.Received(code)
            } else {
                AuthorizationCodeResult.Failed(CallbackFailureReason.CANCELLED)
            }
        }
    }

    /** 向令牌端点交换或刷新令牌。 */
    private fun exchange(
        fields: Map<String, String>,
        fallbackRefreshToken: String?,
    ): ChatGptAuthSession {
        val request = URL("${ChatGptOAuthConfig.ISSUER}/oauth/token").openConnection() as HttpURLConnection
        try {
            request.instanceFollowRedirects = false
            request.connectTimeout = 10_000
            request.readTimeout = 15_000
            request.requestMethod = "POST"
            request.doOutput = true
            request.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            val body = (fields + ("client_id" to ChatGptOAuthConfig.CLIENT_ID))
                .entries
                .joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }
            request.outputStream.use { it.write(body.toByteArray()) }
            val status = request.responseCode
            if (status != 200) {
                runCatching { request.errorStream?.close() }
                throw VoiceControlAuthException.ExchangeFailed(status)
            }
            val responseBody = request.inputStream.bufferedReader(Charsets.UTF_8)
                .use { reader -> reader.readText().take(131_072) }
            return parseChatGptTokenResponse(
                body = responseBody,
                nowMillis = System.currentTimeMillis(),
                fallbackRefreshToken = fallbackRefreshToken,
            ) ?: throw VoiceControlAuthException.InvalidSession
        } finally {
            request.disconnect()
        }
    }
}
