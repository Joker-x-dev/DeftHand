package com.joker.defthand.core.network.result

import com.joker.defthand.core.resource.R
import com.joker.defthand.core.network.interceptor.AuthGateway
import com.joker.defthand.core.model.network.NetworkResponse
import com.joker.defthand.core.network.exception.LoginRequiredException
import com.joker.defthand.core.state.AppDialogState
import com.joker.defthand.core.state.AppSnackbar
import java.io.IOException
import java.io.PrintWriter
import java.io.StringWriter
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import timber.log.Timber
import com.joker.defthand.core.result.Result
import com.joker.defthand.core.result.asResult

/**
 * 网络请求结果处理工具类
 *
 * 处理网络请求的 Loading、Success 和 Error 状态，支持 HTTP 401 自动 token 刷新重试。
 * 当请求收到 HTTP 401 时，自动使用 refreshToken 获取新令牌并重试请求；
 * 刷新失败则退出登录并提示用户重新登录。
 *
 * @author Joker.X
 */
object ResultHandler {

    /** token 刷新互斥锁，防止多个并发 401 请求同时刷新 */
    private val refreshMutex = Mutex()

    /** 认证网关，由认证模块实现，core 只依赖接口 */
    private lateinit var authGateway: AuthGateway

    /** 认证相关副作用的协程作用域，用于登出与导航 */
    private val authScope = MainScope()

    /**
     * Flow 包装类型，用于在刷新成功时传递重试信号
     *
     * @param T 数据类型
     */
    private sealed class FlowResult<out T> {

        /**
         * 普通结果，透传原始 Result
         *
         * @param T 数据类型
         */
        class ResultItem<T>(val result: Result<NetworkResponse<T>>) : FlowResult<T>()

        /** 401 刷新成功标记，触发重试原始请求 */
        data object RetryToken : FlowResult<Nothing>()
    }

    /**
     * 初始化 ResultHandler，注入 token 刷新所需的依赖
     *
     * @param authGateway 认证网关，提供令牌刷新、登出与登录页跳转
     * @author Joker.X
     */
    fun init(authGateway: AuthGateway) {
        this.authGateway = authGateway
    }

    /**
     * 为 Flow 包装 401 自动 token 刷新重试逻辑
     *
     * 原始 Flow 因 HTTP 401 失败时自动刷新令牌，成功后重新订阅原始 Flow 请求重试一次。
     *
     * @param T 数据类型
     * @param originalFlow 原始请求 Flow
     * @return 具备 401 自动刷新重试能力的 Flow
     * @author Joker.X
     */
    private fun <T> withTokenRefresh(
        originalFlow: () -> Flow<Result<NetworkResponse<T>>>
    ): Flow<Result<NetworkResponse<T>>> {
        return originalFlow().map { result ->
            if (result is Result.Error && isUnauthorizedException(result.exception)) {
                val refreshSuccess = refreshToken()
                if (refreshSuccess) {
                    // 刷新成功，标记为需要重试
                    FlowResult.RetryToken
                } else {
                    FlowResult.ResultItem(result)
                }
            } else {
                FlowResult.ResultItem(result)
            }
        }.flatMapConcat { flowResult ->
            when (flowResult) {
                is FlowResult.RetryToken -> {
                    // 新令牌已写入本地存储，AuthInterceptor 读取更新后的 token 重试
                    originalFlow()
                }

                is FlowResult.ResultItem -> {
                    flow { emit(flowResult.result) }
                }
            }
        }
    }

    /**
     * 判断异常是否为 HTTP 401 未授权
     *
     * 兼容异常被包装的情况：Result.Error(Exception(HttpException))
     *
     * @param throwable 异常对象
     * @return 是否为 401 异常
     * @author Joker.X
     */
    private fun isUnauthorizedException(throwable: Throwable): Boolean {
        val actualException = throwable.cause ?: throwable
        return actualException is HttpException && actualException.code() == 401
    }

    /**
     * 使用 refreshToken 刷新访问令牌
     *
     * 直接调用 Retrofit 接口（不经过 ResultHandler），避免递归处理。
     * 内置并发保护，多个并发请求只触发一次刷新。
     *
     * @return 刷新是否成功
     * @author Joker.X
     */
    private suspend fun refreshToken(): Boolean {
        return refreshMutex.withLock {
            try {
                val refreshToken = authGateway.getRefreshToken()
                if (refreshToken.isNullOrEmpty()) {
                    return@withLock false
                }
                // 刷新成功后由认证模块写回令牌，AuthInterceptor 自动读取更新后的 token
                authGateway.refreshAccessToken(refreshToken)
            } catch (e: Exception) {
                Timber.e(e, "Token 刷新失败")
                false
            }
        }
    }

    /**
     * 处理网络请求结果，自动处理 Loading、Success 和 Error 状态
     *
     * @param T 数据类型
     * @param scope CoroutineScope，通常是 viewModelScope
     * @param flow 包含 Result 的 Flow
     * @param showToast 是否显示错误 Toast，默认为 true
     * @param onLoading 加载中状态的回调
     * @param onSuccess 成功状态的回调，接收 NetworkResponse 对象
     * @param onSuccessWithData 成功且有数据状态的回调，接收数据对象
     * @param onError 错误状态的回调，接收错误消息和异常
     * @param onFinally 最终执行的回调，无论成功或失败都会执行
     * @author Joker.X
     */
    fun <T> handleResult(
        scope: CoroutineScope,
        flow: Flow<Result<NetworkResponse<T>>>,
        showToast: Boolean = true,
        onLoading: () -> Unit = {},
        onSuccess: (NetworkResponse<T>) -> Unit = {},
        onSuccessWithData: (T) -> Unit = {},
        onError: (String, Throwable?) -> Unit = { _, _ -> },
        onFinally: () -> Unit = {}
    ) {
        scope.launch {
            try {
                flow.collectLatest { result ->
                    when (result) {
                        is Result.Loading -> onLoading()
                        is Result.Success -> handleSuccess(
                            response = result.data,
                            onSuccess = onSuccess,
                            onSuccessWithData = onSuccessWithData,
                            showToast = showToast,
                            onError = onError
                        )

                        is Result.Error -> handleError(
                            errorMsg = result.exception.message ?: "网络请求失败",
                            throwable = result.exception,
                            showToast = showToast,
                            onError = onError
                        )
                    }
                }
            } catch (e: Exception) {
                handleError(
                    errorMsg = "请求处理异常",
                    throwable = e,
                    showToast = showToast,
                    onError = onError
                )
            } finally {
                onFinally()
            }
        }
    }

    /**
     * 处理网络请求结果的简化版本，直接处理成功的数据
     * 适用于只关心成功数据的场景，并自动包装 401 刷新重试
     *
     * @param T 数据类型
     * @param scope CoroutineScope，通常是 viewModelScope
     * @param flow 包含 Result 的 Flow
     * @param showToast 是否显示错误 Toast，默认为 true
     * @param onLoading 加载中状态的回调
     * @param onData 成功且有数据状态的回调，只有当请求成功且有数据时才会调用
     * @param onError 错误状态的回调，接收错误消息和异常
     * @param onFinally 最终执行的回调，无论成功或失败都会执行
     * @author Joker.X
     */
    fun <T> handleResultWithData(
        scope: CoroutineScope,
        flow: Flow<Result<NetworkResponse<T>>>,
        showToast: Boolean = true,
        onLoading: () -> Unit = {},
        onData: (T) -> Unit,
        onError: (String, Throwable?) -> Unit = { _, _ -> },
        onFinally: () -> Unit = {}
    ) {
        // 包装 401 自动刷新重试逻辑
        val flowWithRefresh = withTokenRefresh { flow }
        handleResult(
            scope = scope,
            flow = flowWithRefresh,
            showToast = showToast,
            onLoading = onLoading,
            onSuccessWithData = onData,
            onError = onError,
            onFinally = onFinally
        )
    }

    /**
     * 获取完整的异常堆栈信息
     *
     * @param throwable 异常对象
     * @return 堆栈信息字符串
     * @author Joker.X
     */
    private fun getStackTraceString(throwable: Throwable): String {
        return StringWriter().apply {
            throwable.printStackTrace(PrintWriter(this))
        }.toString()
    }

    /**
     * 格式化错误日志信息
     *
     * @param errorMsg 错误消息
     * @param throwable 异常对象
     * @param additionalInfo 附加信息
     * @return 格式化后的错误日志
     * @author Joker.X
     */
    private fun formatErrorLog(
        errorMsg: String,
        throwable: Throwable?,
        additionalInfo: String = ""
    ): String = buildString {
        appendLine("=== 网络请求错误 ===")
        appendLine("错误信息: $errorMsg")
        if (additionalInfo.isNotEmpty()) {
            appendLine("附加信息: $additionalInfo")
        }
        throwable?.let {
            appendLine("异常类型: ${it.javaClass.name}")
            appendLine("异常堆栈:")
            appendLine(getStackTraceString(it))
        }
        appendLine("==================")
    }

    /**
     * 获取错误类型描述
     *
     * @param throwable 异常对象
     * @return 错误类型描述
     * @author Joker.X
     */
    private fun getErrorTypeDescription(throwable: Throwable): String = when (throwable) {
        is SerializationException -> buildString {
            append("JSON解析错误\n")
            append("错误位置: ${throwable.message}")
        }

        is SocketTimeoutException -> "网络连接超时"
        is UnknownHostException -> "无法解析主机地址"
        is IOException -> "网络IO异常"
        else -> "未知异常类型"
    }

    /**
     * 处理错误状态
     *
     * @param errorMsg 错误消息
     * @param throwable 异常对象
     * @param showToast 是否显示 Toast
     * @param onError 错误回调
     * @author Joker.X
     */
    private fun handleError(
        errorMsg: String,
        throwable: Throwable?,
        showToast: Boolean,
        onError: (String, Throwable?) -> Unit
    ) {
        // 检测 HTTP 401 未授权：退出登录并提示重新登录
        val actualException = throwable?.cause ?: throwable
        if (actualException is HttpException && actualException.code() == 401) {
            // 立即清除登录状态
            authScope.launch {
                authGateway.logout()
            }
            AppDialogState.confirm(
                title = AppDialogState.resolveString(R.string.login_expired_title),
                summary = AppDialogState.resolveString(R.string.login_expired_message),
                onCancel = null,
                onConfirm = { authGateway.toLogin() },
            )
            onError(errorMsg, throwable)
            return
        }

        // 检测未登录异常（@RequireLogin 注解拦截）
        if (throwable is LoginRequiredException) {
            AppSnackbar.show(R.string.please_login)
            authGateway.toLogin()
            onError(errorMsg, throwable)
            return
        }

        val additionalInfo = throwable?.let { getErrorTypeDescription(it) } ?: ""
        Timber.e(formatErrorLog(errorMsg, throwable, additionalInfo))
        onError(errorMsg, throwable)
        if (showToast) {
            AppSnackbar.show(errorMsg)
        }
    }

    /**
     * 处理成功状态
     *
     * @param T 数据类型
     * @param response 网络响应对象
     * @param onSuccess 成功回调
     * @param onSuccessWithData 成功且有数据回调
     * @param showToast 是否显示 Toast
     * @param onError 错误回调
     * @author Joker.X
     */
    private fun <T> handleSuccess(
        response: NetworkResponse<T>,
        onSuccess: (NetworkResponse<T>) -> Unit,
        onSuccessWithData: (T) -> Unit,
        showToast: Boolean,
        onError: (String, Throwable?) -> Unit
    ) {
        onSuccess(response)
        if (response.isSucceeded) {
            val data = response.data ?: return
            onSuccessWithData(data)
        } else {
            val errorMsg = response.message ?: "未知错误"
            handleError(errorMsg, Exception(errorMsg), showToast, onError)
        }
    }
}
