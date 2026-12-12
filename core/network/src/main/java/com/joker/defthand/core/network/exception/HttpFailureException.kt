package com.joker.defthand.core.network.exception

import java.io.IOException

/**
 * 外部端点 HTTP 失败异常。
 *
 * 用于用户自建接口、订阅更新地址这类第三方端点：它们不返回本应用的统一响应信封，
 * 无法用 `NetworkResponse` 表达业务码，因此以带状态码的异常上抛，由调用方按传输失败处理。
 *
 * 继承 [IOException] 而非 `RuntimeException`：这是传输层失败，调用方按网络错误处理即可，
 * 不应与登录失效等业务异常分支混用。
 *
 * @param code HTTP 状态码
 * @param url 请求地址，为空表示不可知
 * @param cause 底层异常
 * @author Joker.X
 */
class HttpFailureException(
    val code: Int,
    val url: String? = null,
    cause: Throwable? = null,
) : IOException(
    buildString {
        append("HTTP ")
        append(code)
        if (!url.isNullOrBlank()) {
            append(" · ")
            append(url)
        }
    },
    cause,
)
